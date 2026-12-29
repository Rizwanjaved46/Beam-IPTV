package com.example.data.network

import android.util.Base64
import com.example.data.local.AccountProfile
import com.example.data.local.CategoryEntity
import com.example.data.local.EpgProgramEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.MediaType
import com.example.data.local.SeriesEntity
import com.example.data.local.VodEntity
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class XtreamApi(private val http: IptvHttp) {

    private fun apiUrl(account: AccountProfile, action: String? = null, extra: String = ""): String {
        val base = normalizeServerUrl(account.serverUrl)
        val u = URLEncoder.encode(account.username.trim(), "UTF-8")
        val p = URLEncoder.encode(account.password.trim(), "UTF-8")
        val sb = StringBuilder("$base/player_api.php?username=$u&password=$p")
        if (!action.isNullOrBlank()) sb.append("&action=").append(action)
        if (extra.isNotBlank()) sb.append(extra)
        return sb.toString()
    }

    fun authenticate(account: AccountProfile): AccountProfile {
        val raw = http.getString(apiUrl(account))
        val root = JSONObject(raw)
        val userInfo = root.optJSONObject("user_info")
            ?: throw IllegalStateException("Invalid Xtream response: missing user_info")
        val auth = userInfo.optString("auth", "0")
        if (auth != "1" && userInfo.optInt("auth", 0) != 1) {
            throw IllegalStateException("Authentication failed. Check username or password.")
        }
        val status = userInfo.optString("status", "Active")
        val expDate = userInfo.optString("exp_date", "0").toLongOrNull() ?: 0L
        val activeCons = userInfo.optString("active_cons", "0").toIntOrNull() ?: 0
        val maxCons = userInfo.optString("max_connections", "1").toIntOrNull()?.coerceAtLeast(1) ?: 1
        return account.copy(
            serverUrl = normalizeServerUrl(account.serverUrl),
            status = status,
            expiryEpochSec = expDate,
            activeConnections = activeCons,
            maxConnections = maxCons
        )
    }

    fun fetchCategories(account: AccountProfile, type: MediaType): List<CategoryEntity> {
        val action = when (type) {
            MediaType.LIVE -> "get_live_categories"
            MediaType.VOD -> "get_vod_categories"
            MediaType.SERIES -> "get_series_categories"
            MediaType.EPISODE -> return emptyList()
        }
        val raw = http.getString(apiUrl(account, action))
        val arr = parseArraySafely(raw)
        val list = ArrayList<CategoryEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("category_id").ifBlank { continue }
            val name = obj.optString("category_name").ifBlank { "Category $id" }
            list.add(
                CategoryEntity(
                    mediaType = type.name,
                    categoryId = id,
                    categoryName = name,
                    sortOrder = i
                )
            )
        }
        return list
    }

    fun fetchLiveChannels(account: AccountProfile): List<LiveChannelEntity> {
        val raw = http.getString(apiUrl(account, "get_live_streams"))
        val arr = parseArraySafely(raw)
        val list = ArrayList<LiveChannelEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamId = obj.optString("stream_id").toIntOrNull()
                ?: obj.optInt("stream_id", -1).takeIf { it > 0 } ?: continue
            val name = obj.optString("name").ifBlank { "Channel $streamId" }
            val num = obj.optString("num").toIntOrNull() ?: (i + 1)
            val icon = obj.optString("stream_icon").takeIf { it != "null" }.orEmpty()
            val epgId = obj.optString("epg_channel_id").takeIf { it != "null" }.orEmpty()
            val catId = obj.optString("category_id").takeIf { it != "null" }.orEmpty()
            val tvArchive = obj.optString("tv_archive").toIntOrNull() ?: obj.optInt("tv_archive", 0)
            val archiveDuration = obj.optString("tv_archive_duration").toIntOrNull()
                ?: obj.optInt("tv_archive_duration", 0)
            list.add(
                LiveChannelEntity(
                    streamId = streamId,
                    num = num,
                    name = name,
                    streamIcon = icon,
                    epgChannelId = epgId,
                    categoryId = catId,
                    qualityTag = detectQualityTag(name),
                    tvArchive = tvArchive,
                    tvArchiveDuration = archiveDuration
                )
            )
        }
        return list
    }

    fun fetchVodStreams(account: AccountProfile): List<VodEntity> {
        val raw = http.getString(apiUrl(account, "get_vod_streams"))
        val arr = parseArraySafely(raw)
        val list = ArrayList<VodEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamId = obj.optString("stream_id").toIntOrNull()
                ?: obj.optInt("stream_id", -1).takeIf { it > 0 } ?: continue
            val name = obj.optString("name").ifBlank { "Movie $streamId" }
            list.add(
                VodEntity(
                    streamId = streamId,
                    name = name,
                    streamIcon = obj.optString("stream_icon").takeIf { it != "null" }.orEmpty(),
                    categoryId = obj.optString("category_id").takeIf { it != "null" }.orEmpty(),
                    rating = obj.optString("rating").takeIf { it != "null" && it != "0" }.orEmpty(),
                    containerExtension = obj.optString("container_extension", "mp4").ifBlank { "mp4" },
                    added = normalizeEpochSeconds(obj.optString("added"))
                )
            )
        }
        return list
    }

    fun fetchVodInfo(account: AccountProfile, base: VodEntity): VodEntity {
        val raw = http.getString(apiUrl(account, "get_vod_info", "&vod_id=${base.streamId}"))
        val root = JSONObject(raw)
        val info = root.optJSONObject("info") ?: return base.copy(detailLoaded = true)
        val backdrop = info.optJSONArray("backdrop_path")?.optString(0).orEmpty()
            .ifBlank { info.optString("movie_image").takeIf { it != "null" }.orEmpty() }
        return base.copy(
            plot = info.optString("plot").ifBlank { info.optString("description") }
                .takeIf { it != "null" }.orEmpty(),
            cast = info.optString("cast").takeIf { it != "null" }.orEmpty(),
            director = info.optString("director").takeIf { it != "null" }.orEmpty(),
            releaseDate = info.optString("releasedate").takeIf { it != "null" }.orEmpty(),
            duration = info.optString("duration").takeIf { it != "null" }.orEmpty(),
            rating = info.optString("rating").takeIf { it != "null" && it.isNotBlank() } ?: base.rating,
            backdropUrl = backdrop.ifBlank { base.streamIcon },
            detailLoaded = true
        )
    }

    fun fetchSeries(account: AccountProfile): List<SeriesEntity> {
        val raw = http.getString(apiUrl(account, "get_series"))
        val arr = parseArraySafely(raw)
        val list = ArrayList<SeriesEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val seriesId = obj.optString("series_id").toIntOrNull()
                ?: obj.optInt("series_id", -1).takeIf { it > 0 } ?: continue
            val backdrop = obj.optJSONArray("backdrop_path")?.optString(0).orEmpty()
            list.add(
                SeriesEntity(
                    seriesId = seriesId,
                    name = obj.optString("name").ifBlank { "Series $seriesId" },
                    cover = obj.optString("cover").takeIf { it != "null" }.orEmpty(),
                    categoryId = obj.optString("category_id").takeIf { it != "null" }.orEmpty(),
                    rating = obj.optString("rating").takeIf { it != "null" && it != "0" }.orEmpty(),
                    plot = obj.optString("plot").takeIf { it != "null" }.orEmpty(),
                    cast = obj.optString("cast").takeIf { it != "null" }.orEmpty(),
                    director = obj.optString("director").takeIf { it != "null" }.orEmpty(),
                    releaseDate = obj.optString("releaseDate").takeIf { it != "null" }.orEmpty(),
                    genre = obj.optString("genre").takeIf { it != "null" }.orEmpty(),
                    backdropUrl = backdrop,
                    lastModified = normalizeEpochSeconds(obj.optString("last_modified"))
                )
            )
        }
        return list
    }

    fun fetchSeriesInfo(account: AccountProfile, base: SeriesEntity): Pair<SeriesEntity, List<EpisodeEntity>> {
        val raw = http.getString(apiUrl(account, "get_series_info", "&series_id=${base.seriesId}"))
        val root = JSONObject(raw)
        val info = root.optJSONObject("info")
        val updated = if (info != null) {
            base.copy(
                plot = info.optString("plot").takeIf { it != "null" && it.isNotBlank() } ?: base.plot,
                cast = info.optString("cast").takeIf { it != "null" && it.isNotBlank() } ?: base.cast,
                director = info.optString("director").takeIf { it != "null" && it.isNotBlank() } ?: base.director,
                genre = info.optString("genre").takeIf { it != "null" && it.isNotBlank() } ?: base.genre,
                rating = info.optString("rating").takeIf { it != "null" && it.isNotBlank() } ?: base.rating,
                releaseDate = info.optString("releaseDate").takeIf { it != "null" && it.isNotBlank() } ?: base.releaseDate,
                backdropUrl = info.optJSONArray("backdrop_path")?.optString(0).orEmpty()
                    .ifBlank { base.backdropUrl.ifBlank { base.cover } },
                detailLoaded = true
            )
        } else {
            base.copy(detailLoaded = true)
        }

        val episodesObj = root.optJSONObject("episodes")
        val episodes = mutableListOf<EpisodeEntity>()
        if (episodesObj != null) {
            val keys = episodesObj.keys()
            while (keys.hasNext()) {
                val seasonKey = keys.next()
                val arr = episodesObj.optJSONArray(seasonKey) ?: continue
                for (i in 0 until arr.length()) {
                    val ep = arr.optJSONObject(i) ?: continue
                    val id = ep.optString("id").ifBlank { continue }
                    val infoObj = ep.optJSONObject("info")
                    episodes.add(
                        EpisodeEntity(
                            episodeId = id,
                            seriesId = base.seriesId,
                            seasonNumber = ep.optString("season").toIntOrNull()
                                ?: seasonKey.toIntOrNull() ?: 1,
                            episodeNumber = ep.optString("episode_num").toIntOrNull() ?: (i + 1),
                            title = ep.optString("title").ifBlank { "Episode ${i + 1}" },
                            containerExtension = ep.optString("container_extension", "mp4").ifBlank { "mp4" },
                            plot = infoObj?.optString("plot").takeIf { it != "null" }.orEmpty(),
                            duration = infoObj?.optString("duration").takeIf { it != "null" }.orEmpty(),
                            stillUrl = infoObj?.optString("movie_image").takeIf { it != "null" }.orEmpty()
                        )
                    )
                }
            }
        }
        return updated to episodes
    }

    fun fetchShortEpg(account: AccountProfile, channel: LiveChannelEntity, limit: Int = 12): List<EpgProgramEntity> {
        val raw = http.getString(
            apiUrl(account, "get_short_epg", "&stream_id=${channel.streamId}&limit=$limit")
        )
        val root = JSONObject(raw)
        val listings = root.optJSONArray("epg_listings") ?: return emptyList()
        val result = ArrayList<EpgProgramEntity>(listings.length())
        for (i in 0 until listings.length()) {
            val obj = listings.optJSONObject(i) ?: continue
            val startSec = obj.optString("start_timestamp").toLongOrNull()
                ?: parseUtcString(obj.optString("start"))
            val endSec = obj.optString("stop_timestamp").toLongOrNull()
                ?: parseUtcString(obj.optString("end"))
            if (startSec <= 0L || endSec <= startSec) continue
            val title = decodeMaybeBase64(obj.optString("title"))
            val desc = decodeMaybeBase64(obj.optString("description"))
            val hasArchive = obj.optString("has_archive") == "1" || obj.optInt("has_archive", 0) == 1 ||
                channel.tvArchive == 1
            result.add(
                EpgProgramEntity(
                    id = "${channel.streamId}_$startSec",
                    epgChannelId = channel.epgChannelId.ifBlank { channel.streamId.toString() },
                    streamId = channel.streamId,
                    title = title.ifBlank { "Scheduled Programme" },
                    description = desc,
                    startUtcMs = startSec * 1000L,
                    endUtcMs = endSec * 1000L,
                    hasArchive = hasArchive
                )
            )
        }
        return result
    }

    companion object {
        fun normalizeServerUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }

        private fun encodeSegment(raw: String): String =
            URLEncoder.encode(raw.trim(), "UTF-8").replace("+", "%20")

        fun buildLiveUrl(account: AccountProfile, streamId: Int, ext: String): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            return if (ext.isBlank()) {
                "$base/$u/$p/$streamId"
            } else {
                "$base/live/$u/$p/$streamId.$ext"
            }
        }

        fun buildShortLiveTsUrl(account: AccountProfile, streamId: Int): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            return "$base/$u/$p/$streamId.ts"
        }

        fun buildLegacyLiveUrl(account: AccountProfile, streamId: Int): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            return "$base/$u/$p/$streamId"
        }

        fun buildCatchupUrl(
            account: AccountProfile,
            streamId: Int,
            startUtcMs: Long,
            durationMins: Int,
            ext: String = "ts"
        ): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            val formatter = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val startParam = formatter.format(Date(startUtcMs))
            val safeDuration = durationMins.coerceAtLeast(1)
            return "$base/timeshift/$u/$p/$safeDuration/$startParam/$streamId.$ext"
        }

        fun buildVodUrl(account: AccountProfile, streamId: Int, ext: String): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            val safeExt = ext.ifBlank { "mp4" }
            return "$base/movie/$u/$p/$streamId.$safeExt"
        }

        fun buildSeriesEpisodeUrl(account: AccountProfile, episodeId: String, ext: String): String {
            val base = normalizeServerUrl(account.serverUrl)
            val u = encodeSegment(account.username)
            val p = encodeSegment(account.password)
            val safeExt = ext.ifBlank { "mp4" }
            return "$base/series/$u/$p/$episodeId.$safeExt"
        }

        private fun parseArraySafely(raw: String): JSONArray {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray()
        }

        private fun decodeMaybeBase64(value: String): String {
            if (value.isBlank() || value == "null") return ""
            return runCatching {
                val decoded = Base64.decode(value, Base64.DEFAULT)
                val text = String(decoded, Charsets.UTF_8)
                // Only accept decoded string if it contains printable characters
                if (text.isNotBlank() && text.none { it.code < 9 || (it.code in 14..31) }) {
                    text.trim()
                } else {
                    value
                }
            }.getOrDefault(value)
        }

        private fun parseUtcString(raw: String): Long {
            if (raw.isBlank() || raw == "null") return 0L
            return runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                (fmt.parse(raw)?.time ?: 0L) / 1000L
            }.getOrDefault(0L)
        }

        private fun normalizeEpochSeconds(raw: String): Long {
            val cleaned = raw.trim()
            if (cleaned.isBlank() || cleaned == "null") return 0L
            val numeric = cleaned.toLongOrNull()
            if (numeric != null && numeric > 0L) {
                return if (numeric > 10_000_000_000L) numeric / 1000L else numeric
            }
            return parseUtcString(cleaned)
        }

        fun detectQualityTag(name: String): String {
            val upper = name.uppercase(Locale.US)
            return when {
                upper.contains("4K") || upper.contains("UHD") || upper.contains("2160") -> "4K"
                upper.contains("FHD") || upper.contains("1080") -> "FHD"
                upper.contains("HD") || upper.contains("720") -> "HD"
                upper.contains("SD") -> "SD"
                else -> ""
            }
        }
    }
}
