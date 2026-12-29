package com.example.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.ui.AspectRatioFrameLayout
import com.example.data.local.BufferProfile
import com.example.data.local.LiveStreamFormat
import com.example.data.local.MediaType
import com.example.data.local.UserAgentPreset
import com.example.data.network.IptvHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PlayerAspectMode(val label: String, val resizeMode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("Fill", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

data class TrackOption(
    val id: String,
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val trackType: Int,
    val selected: Boolean
)

data class PlaybackRequest(
    val url: String,
    val fallbackUrls: List<String> = emptyList(),
    val title: String,
    val subtitle: String = "",
    val mediaType: MediaType,
    val contentId: String,
    val posterUrl: String = "",
    val containerExtension: String = "ts",
    val seriesId: Int? = null,
    val startPositionMs: Long = 0L,
    val qualityTag: String = "",
    val isCatchUp: Boolean = false
) {
    fun allCandidateUrls(): List<String> =
        (listOf(url) + fallbackUrls).filter { it.isNotBlank() }.distinct()
}

data class PlayerUiState(
    val currentRequest: PlaybackRequest? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val reconnectAttempt: Int = 0,
    val maxReconnectAttempts: Int = 3,
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val aspectMode: PlayerAspectMode = PlayerAspectMode.FIT,
    val activeFormatLabel: String = LiveStreamFormat.TS.label,
    val subtitleTracks: List<TrackOption> = emptyList(),
    val audioTracks: List<TrackOption> = emptyList(),
    val videoTracks: List<TrackOption> = emptyList()
)

@OptIn(UnstableApi::class)
class StreamPlayerController(
    private val context: Context,
    private val iptvHttp: IptvHttp
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var activeProfile: BufferProfile = BufferProfile.BALANCED
    private var candidateUrls: List<String> = emptyList()
    private var candidateIndex: Int = 0
    private var forcedMimeUrls = mutableSetOf<String>()
    private var triedVodRecoveries = mutableSetOf<String>()
    private var lastConfiguredUa: String = iptvHttp.currentUserAgent
    private var activeUaOverride: String? = null
    private var preferPlatformHttp: Boolean = false
    private var reconnectJob: Job? = null
    private var probeJob: Job? = null
    private var progressJob: Job? = null
    private var checkpointCounter = 0

    var onProgressCheckpoint: ((PlaybackRequest, Long, Long) -> Unit)? = null

    private var _exoPlayer: ExoPlayer? = null
    val exoPlayer: ExoPlayer
        get() = _exoPlayer ?: buildPlayer(activeProfile).also { _exoPlayer = it }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private fun effectiveUserAgent(): String {
        if (iptvHttp.currentUserAgent != lastConfiguredUa) {
            lastConfiguredUa = iptvHttp.currentUserAgent
            activeUaOverride = null
            preferPlatformHttp = false
        }
        return activeUaOverride ?: iptvHttp.currentUserAgent
    }

    private fun createDataSourceFactory(
        userAgentOverride: String? = null,
        usePlatformHttp: Boolean = preferPlatformHttp,
        isVod: Boolean = false
    ): DataSource.Factory {
        val ua = userAgentOverride ?: effectiveUserAgent()
        return if (usePlatformHttp) {
            DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(12_000)
                .setReadTimeoutMs(25_000)
                .setDefaultRequestProperties(
                    mapOf(
                        "Accept" to "*/*",
                        "Accept-Encoding" to "identity"
                    )
                )
        } else {
            val httpClient = if (isVod) iptvHttp.vodClient else iptvHttp.streamClient
            OkHttpDataSource.Factory(httpClient)
                .setUserAgent(ua)
        }
    }

    private fun createTsOnlyExtractorsFactory(): ExtractorsFactory = ExtractorsFactory {
        arrayOf(
            TsExtractor(
                TsExtractor.MODE_MULTI_PMT,
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS,
                TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES
            )
        )
    }

    private fun createDefaultExtractorsFactory(): DefaultExtractorsFactory =
        DefaultExtractorsFactory()
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                    DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
            )

    private fun buildPlayer(profile: BufferProfile): ExoPlayer {
        val dataSourceFactory = createDataSourceFactory()
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, createDefaultExtractorsFactory())
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                profile.minBufferMs,
                profile.maxBufferMs,
                profile.bufferForPlaybackMs,
                profile.bufferForPlaybackAfterRebufferMs
            )
            .build()

        return ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
            }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                statusNotice = if (isPlaying) null else _state.value.statusNotice
            )
            if (!isPlaying) {
                emitCheckpointNow()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _state.value = _state.value.copy(isBuffering = true)
                }
                Player.STATE_READY -> {
                    reconnectJob?.cancel()
                    probeJob?.cancel()
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        reconnectAttempt = 0,
                        errorMessage = null,
                        statusNotice = null,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
                Player.STATE_ENDED -> {
                    val req = _state.value.currentRequest
                    if (req != null && req.mediaType == MediaType.LIVE && !req.isCatchUp) {
                        handleLiveEndedUnexpectedly(req)
                    } else {
                        _state.value = _state.value.copy(isBuffering = false, isPlaying = false)
                        emitCheckpointNow()
                    }
                }
                Player.STATE_IDLE -> {
                    _state.value = _state.value.copy(isBuffering = false)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            parseTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            val req = _state.value.currentRequest ?: return
            handlePlaybackFailure(req, error)
        }
    }

    fun applyConfig(profile: BufferProfile) {
        if (profile != activeProfile) {
            activeProfile = profile
            val oldRequest = _state.value.currentRequest
            val resumePos = _exoPlayer?.currentPosition ?: 0L
            releaseInternal()
            if (oldRequest != null) {
                play(oldRequest.copy(startPositionMs = resumePos))
            }
        }
    }

    /**
     * Synchronously stops, clears active media, and evicts idle OkHttp sockets before opening
     * the next stream so max_connections: 1 IPTV accounts immediately release the slot.
     */
    fun play(request: PlaybackRequest) {
        reconnectJob?.cancel()
        probeJob?.cancel()
        forcedMimeUrls.clear()
        triedVodRecoveries.clear()
        candidateUrls = request.allCandidateUrls()
        candidateIndex = 0

        val hadActive = _state.value.currentRequest != null
        val player = exoPlayer
        player.stop()
        player.clearMediaItems()
        if (hadActive) {
            iptvHttp.cancelStreamCalls()
        }

        val initialUrl = candidateUrls.firstOrNull() ?: request.url
        val formatLabel = formatLabelFor(initialUrl, request.containerExtension)

        _state.value = _state.value.copy(
            currentRequest = request,
            isBuffering = true,
            reconnectAttempt = 0,
            statusNotice = null,
            errorMessage = null,
            positionMs = request.startPositionMs,
            durationMs = 0L,
            activeFormatLabel = formatLabel,
            subtitleTracks = emptyList(),
            audioTracks = emptyList(),
            videoTracks = emptyList()
        )

        val isLiveTs = request.mediaType == MediaType.LIVE && !request.isCatchUp
        val forcedMime = if (isLiveTs) MimeTypes.VIDEO_MP2T else null
        if (hadActive) {
            reconnectJob = scope.launch {
                // Allow max_connections: 1 Xtream panels to tear down the previous TCP session
                delay(220L)
                loadUrl(initialUrl, request.startPositionMs, forcedMime = forcedMime, tsOnly = isLiveTs, isVod = !isLiveTs)
                startProgressTicker()
            }
        } else {
            loadUrl(initialUrl, request.startPositionMs, forcedMime = forcedMime, tsOnly = isLiveTs, isVod = !isLiveTs)
            startProgressTicker()
        }
    }

    private fun buildMediaSource(
        url: String,
        forcedMime: String?,
        userAgentOverride: String? = null,
        usePlatformHttp: Boolean = preferPlatformHttp,
        isVod: Boolean = false
    ): MediaSource {
        val dataSourceFactory = createDataSourceFactory(userAgentOverride, usePlatformHttp, isVod = isVod)
        // Only force MIME for live MPEG-TS; let VOD/Series auto-sniff because Xtream panels
        // frequently serve MKV/TS/HLS payloads behind .mp4 URLs.
        val mime = forcedMime

        val itemBuilder = MediaItem.Builder().setUri(Uri.parse(url))
        if (mime != null) itemBuilder.setMimeType(mime)
        val mediaItem = itemBuilder.build()

        return when (mime) {
            MimeTypes.VIDEO_MP2T -> {
                ProgressiveMediaSource.Factory(dataSourceFactory, createDefaultExtractorsFactory())
                    .createMediaSource(mediaItem)
            }
            else -> {
                DefaultMediaSourceFactory(dataSourceFactory, createDefaultExtractorsFactory())
                    .createMediaSource(mediaItem)
            }
        }
    }

    private fun formatLabelFor(url: String, fallbackExt: String): String {
        val cleanPath = url.substringBefore("?").lowercase()
        return when {
            cleanPath.endsWith(".ts") || fallbackExt.equals("ts", true) -> LiveStreamFormat.TS.label
            cleanPath.endsWith(".mkv") -> "MKV"
            cleanPath.endsWith(".mp4") || cleanPath.endsWith(".m4v") -> "MP4"
            cleanPath.endsWith(".avi") -> "AVI"
            else -> fallbackExt.uppercase()
        }
    }

    private fun loadUrl(
        url: String,
        startPositionMs: Long,
        forcedMime: String?,
        tsOnly: Boolean = false,
        userAgentOverride: String? = null,
        usePlatformHttp: Boolean = preferPlatformHttp,
        isVod: Boolean = false
    ) {
        val player = exoPlayer
        val mediaSource = if (tsOnly) {
            val item = MediaItem.Builder()
                .setUri(Uri.parse(url))
                .setMimeType(MimeTypes.VIDEO_MP2T)
                .build()
            ProgressiveMediaSource.Factory(
                createDataSourceFactory(userAgentOverride, usePlatformHttp, isVod = false),
                createTsOnlyExtractorsFactory()
            ).createMediaSource(item)
        } else {
            buildMediaSource(url, forcedMime, userAgentOverride, usePlatformHttp, isVod = isVod)
        }
        player.setMediaSource(mediaSource)
        if (startPositionMs > 0L) {
            player.seekTo(startPositionMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    private fun shortUaLabel(ua: String): String =
        UserAgentPreset.entries.firstOrNull { it.headerValue == ua }?.label ?: ua.take(18)

    private fun safeSnippet(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().take(120)

    private fun launchSmartTsProbe(req: PlaybackRequest, reasonKey: String) {
        if (!forcedMimeUrls.add(reasonKey)) {
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                statusNotice = null,
                errorMessage = "Empty or unsupported MPEG-TS stream. Channel may be offline or blocked."
            )
            return
        }

        probeJob?.cancel()
        probeJob = scope.launch {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            iptvHttp.cancelStreamCalls()
            delay(250L)

            val currentUa = effectiveUserAgent()
            val urls = candidateUrls.ifEmpty { listOf(req.url) }.distinct()
            val fallbackUas = UserAgentPreset.entries
                .map { it.headerValue }
                .filterNot { it == currentUa }

            val probes = mutableListOf<Pair<String, IptvHttp.StreamProbeResult>>()
            var winner: Pair<String, IptvHttp.StreamProbeResult>? = null

            suspend fun tryProbe(
                url: String,
                ua: String,
                usePlatform: Boolean,
                notice: String
            ): IptvHttp.StreamProbeResult? {
                _state.value = _state.value.copy(isBuffering = true, statusNotice = notice, errorMessage = null)
                val res = withContext(Dispatchers.IO) {
                    if (usePlatform) {
                        iptvHttp.probeStreamWithPlatformHttp(url, ua)
                    } else {
                        iptvHttp.probeStream(url, ua)
                    }
                }
                if (res != null) {
                    val engine = if (res.usedPlatformHttp) "HttpURL" else "OkHttp"
                    Log.w(
                        "BeamPlayer",
                        "TSProbe engine=$engine ua=${shortUaLabel(res.userAgentUsed)} code=${res.httpCode} redir=${res.redirected} ct=${res.contentType} cl=${res.contentLength} srv=${res.serverHeader} bytes=${res.firstBytes.size} ts=${res.looksLikeMpegTs} hls=${res.looksLikeHls} snippet=${safeSnippet(res.previewText)}"
                    )
                    probes.add(url to res)
                    if (res.looksLikeMpegTs) {
                        winner = url to res
                    }
                }
                return res
            }

            // 1) Try each TS URL variant with current UA on OkHttp (only abort early on 401 auth failure)
            for ((idx, u) in urls.withIndex()) {
                val p = tryProbe(u, currentUa, false, "Finding stream (${idx + 1}/${urls.size})...")
                if (winner != null) break
                if (p?.httpCode == 401) break
                delay(80L)
            }

            // 2) If OkHttp got empty HTTP 200 / rejection, try platform HttpURLConnection
            if (winner == null) {
                tryProbe(urls.first(), currentUa, true, "Trying native HTTP engine...")
                if (winner == null) delay(80L)
            }

            // 3) Probe top player User-Agents concisely using the fast probeClient
            if (winner == null) {
                val priorityUas = listOf(
                    UserAgentPreset.VLC.headerValue,
                    UserAgentPreset.LAVF.headerValue,
                    UserAgentPreset.XCIPTV.headerValue,
                    UserAgentPreset.IPTV_SMARTERS.headerValue
                ).filterNot { it == currentUa }
                val firstUrl = urls.first()
                for (ua in priorityUas) {
                    val label = shortUaLabel(ua)
                    val p = tryProbe(firstUrl, ua, false, "Trying $label...")
                    if (winner != null) break
                    if (p?.httpCode == 200 && p.firstBytes.isEmpty() &&
                        (ua == UserAgentPreset.VLC.headerValue || ua == UserAgentPreset.LAVF.headerValue)
                    ) {
                        delay(80L)
                        tryProbe(firstUrl, ua, true, "Trying $label (HTTP)...")
                        if (winner != null) break
                    }
                    delay(80L)
                }
            }

            val found = winner
            if (found != null) {
                val (winUrl, winRes) = found
                activeUaOverride = winRes.userAgentUsed
                preferPlatformHttp = winRes.usedPlatformHttp
                candidateIndex = urls.indexOf(winUrl).coerceAtLeast(0)
                val engineLabel = if (winRes.usedPlatformHttp) "HTTP" else "TS"
                _state.value = _state.value.copy(
                    isBuffering = true,
                    activeFormatLabel = LiveStreamFormat.TS.label,
                    statusNotice = "Locked $engineLabel · ${shortUaLabel(winRes.userAgentUsed)}",
                    errorMessage = null
                )
                delay(200L)
                loadUrl(
                    url = winUrl,
                    startPositionMs = 0L,
                    forcedMime = MimeTypes.VIDEO_MP2T,
                    tsOnly = true,
                    userAgentOverride = winRes.userAgentUsed,
                    usePlatformHttp = winRes.usedPlatformHttp
                )
                return@launch
            }

            val last = probes.lastOrNull()?.second
            val first = probes.firstOrNull()?.second ?: last
            val detail = when {
                probes.any { it.second.looksLikeHls } ->
                    "Server sent HLS playlist instead of MPEG-TS (HTTP ${first?.httpCode ?: 200})."
                first != null && first.httpCode >= 400 ->
                    "HTTP ${first.httpCode}${if (first.serverHeader.isNotBlank()) " (${first.serverHeader})" else ""}: ${safeSnippet(first.previewText).ifBlank { "Server rejected MPEG-TS stream." }}"
                first != null && first.firstBytes.isEmpty() -> {
                    val meta = buildList {
                        add("HTTP ${first.httpCode}")
                        if (first.contentType.isNotBlank()) add(first.contentType.substringBefore(";"))
                        if (first.contentLength.isNotBlank()) add("len=${first.contentLength}")
                        if (first.redirected) add("redir=yes")
                        if (first.serverHeader.isNotBlank()) add(first.serverHeader)
                    }.joinToString(" · ")
                    "Empty response ($meta) across all TS URLs & UAs. Channel may be offline, geo/IP-blocked, or connection limit reached."
                }
                first != null && safeSnippet(first.previewText).isNotBlank() ->
                    "Server returned ${first.contentType.ifBlank { "text" }}: ${safeSnippet(first.previewText)}"
                else ->
                    "No valid MPEG-TS data returned. Channel may be offline or check User-Agent in Settings."
            }
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                statusNotice = null,
                errorMessage = detail
            )
        }
    }

    private fun handleLiveEndedUnexpectedly(req: PlaybackRequest) {
        val currentUrl = candidateUrls.getOrElse(candidateIndex) { req.url }
        launchSmartTsProbe(req, "ended:$currentUrl")
    }

    private fun handlePlaybackFailure(req: PlaybackRequest, error: PlaybackException) {
        val cause = error.cause
        val httpCode = (cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        val isFormatError = cause is UnrecognizedInputFormatException
        val currentUrl = candidateUrls.getOrElse(candidateIndex) { req.url }
        val isLiveTs = req.mediaType == MediaType.LIVE && !req.isCatchUp

        // Live TV: auto-fallback to flexible extractors on format error once before full probe,
        // and launch fast TS probe on format / 403 / 404 / 405 / IO failures.
        if (isLiveTs) {
            if (isFormatError && forcedMimeUrls.add("flex:$currentUrl")) {
                _state.value = _state.value.copy(
                    isBuffering = true,
                    statusNotice = "Retrying stream decoder...",
                    errorMessage = null
                )
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    delay(150L)
                    loadUrl(
                        url = currentUrl,
                        startPositionMs = 0L,
                        forcedMime = null,
                        tsOnly = false,
                        isVod = false
                    )
                }
                return
            }
            if (isFormatError || httpCode in listOf(403, 404, 405)) {
                launchSmartTsProbe(req, "probe:$currentUrl:${httpCode ?: "fmt"}")
                return
            }
        } else {
            // VOD / Series / Catch-up: fast targeted recovery across engine, UA, and container ext
            if (httpCode != 401 && launchNextVodRecovery(req, currentUrl, httpCode)) {
                return
            }
        }

        val isNonRetryableHttp = httpCode != null && httpCode in listOf(401, 403, 404, 405, 410)
        if ((isNonRetryableHttp || isFormatError) && candidateIndex + 1 < candidateUrls.size && httpCode != 401) {
            advanceToNextCandidate(req)
            return
        }

        if (isNonRetryableHttp) {
            val friendlyMsg = when (httpCode) {
                405 -> "Server rejected request (HTTP 405). Try changing User-Agent in Settings."
                401, 403 -> "Stream access denied (HTTP $httpCode). Check account expiry or active connections."
                404, 410 -> "Stream not found (HTTP $httpCode). Refresh DB in Settings."
                else -> "Stream server returned HTTP $httpCode."
            }
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                statusNotice = null,
                errorMessage = friendlyMsg
            )
            return
        }

        if (isFormatError) {
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                statusNotice = null,
                errorMessage = "Unsupported stream format. Try another channel, movie, or User-Agent."
            )
            return
        }

        val nextAttempt = _state.value.reconnectAttempt + 1
        if (nextAttempt <= _state.value.maxReconnectAttempts) {
            if (candidateIndex + 1 < candidateUrls.size) {
                candidateIndex++
            }
            // On second retry, flip HTTP engine automatically for live streams too
            val usePlatform = if (nextAttempt >= 2) !preferPlatformHttp else preferPlatformHttp
            val targetUrl = candidateUrls.getOrElse(candidateIndex) { req.url }
            val backoffMs = (600L * nextAttempt).coerceAtMost(2000L)
            _state.value = _state.value.copy(
                reconnectAttempt = nextAttempt,
                isBuffering = true,
                activeFormatLabel = formatLabelFor(targetUrl, req.containerExtension),
                statusNotice = "Reconnecting ($nextAttempt/${_state.value.maxReconnectAttempts})...",
                errorMessage = null
            )
            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                iptvHttp.cancelStreamCalls()
                delay(backoffMs)
                val seek = if (isLiveTs) 0L else _state.value.positionMs
                loadUrl(
                    url = targetUrl,
                    startPositionMs = seek,
                    forcedMime = if (isLiveTs) MimeTypes.VIDEO_MP2T else null,
                    tsOnly = isLiveTs && nextAttempt == 1,
                    usePlatformHttp = usePlatform,
                    isVod = !isLiveTs
                )
            }
        } else {
            _state.value = _state.value.copy(
                isBuffering = false,
                isPlaying = false,
                statusNotice = null,
                errorMessage = "${error.localizedMessage ?: "Stream connection error"}. Tap Retry to reconnect."
            )
        }
    }

    private fun launchNextVodRecovery(
        req: PlaybackRequest,
        currentUrl: String,
        httpCode: Int?
    ): Boolean {
        val currentUa = effectiveUserAgent()
        val steps = buildList {
            // 1) Switch to Android native HttpURLConnection (bypasses OkHttp TLS/fingerprint blocks)
            add(Triple(currentUrl, currentUa, true) to "Switching engine...")
            // 2) Try top alternate player User-Agents (VLC, Lavf, XCIPTV)
            val altUas = listOf(
                UserAgentPreset.VLC.headerValue,
                UserAgentPreset.LAVF.headerValue,
                UserAgentPreset.XCIPTV.headerValue
            ).filterNot { it == currentUa }
            for (ua in altUas) {
                add(Triple(currentUrl, ua, false) to "Trying ${shortUaLabel(ua)}...")
            }
            // 3) Try alternate container extension URLs (.mp4 <-> .mkv <-> .ts)
            if (httpCode != 403) {
                for (altUrl in candidateUrls.drop(1)) {
                    add(Triple(altUrl, currentUa, false) to "Trying ${formatLabelFor(altUrl, req.containerExtension)}...")
                }
            }
        }

        val next = steps.firstOrNull { (combo, _) ->
            val key = "${combo.first}|${combo.second}|${combo.third}"
            triedVodRecoveries.add(key)
        } ?: return false

        val (targetUrl, ua, usePlatform) = next.first
        val notice = next.second
        _state.value = _state.value.copy(
            isBuffering = true,
            statusNotice = notice,
            activeFormatLabel = formatLabelFor(targetUrl, req.containerExtension),
            errorMessage = null
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            iptvHttp.cancelStreamCalls()
            delay(180L)
            loadUrl(
                url = targetUrl,
                startPositionMs = _state.value.positionMs,
                forcedMime = null,
                tsOnly = false,
                userAgentOverride = ua,
                usePlatformHttp = usePlatform,
                isVod = true
            )
        }
        return true
    }

    private fun advanceToNextCandidate(req: PlaybackRequest) {
        candidateIndex++
        val nextUrl = candidateUrls[candidateIndex]
        val nextLabel = formatLabelFor(nextUrl, req.containerExtension)
        val isLiveTs = req.mediaType == MediaType.LIVE && !req.isCatchUp
        _state.value = _state.value.copy(
            isBuffering = true,
            statusNotice = "Trying $nextLabel...",
            activeFormatLabel = nextLabel,
            errorMessage = null
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            iptvHttp.cancelStreamCalls()
            delay(200L)
            loadUrl(
                url = nextUrl,
                startPositionMs = if (isLiveTs) 0L else _state.value.positionMs,
                forcedMime = if (isLiveTs) MimeTypes.VIDEO_MP2T else null,
                tsOnly = isLiveTs,
                isVod = !isLiveTs
            )
        }
    }

    fun retry() {
        val req = _state.value.currentRequest ?: return
        val seek = if (req.mediaType == MediaType.LIVE && !req.isCatchUp) 0L else _state.value.positionMs
        play(req.copy(startPositionMs = seek))
    }

    fun togglePlayPause() {
        val player = _exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun pause() {
        _exoPlayer?.pause()
    }

    fun seekBy(deltaMs: Long) {
        val player = _exoPlayer ?: return
        val dur = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        val target = (player.currentPosition + deltaMs).coerceIn(0L, dur)
        player.seekTo(target)
        _state.value = _state.value.copy(positionMs = target)
    }

    fun seekTo(positionMs: Long) {
        val player = _exoPlayer ?: return
        player.seekTo(positionMs.coerceAtLeast(0L))
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    fun cycleAspectMode() {
        val entries = PlayerAspectMode.entries
        val next = entries[(entries.indexOf(_state.value.aspectMode) + 1) % entries.size]
        _state.value = _state.value.copy(aspectMode = next)
    }

    fun setAspectMode(mode: PlayerAspectMode) {
        _state.value = _state.value.copy(aspectMode = mode)
    }

    fun selectTrack(option: TrackOption) {
        val player = _exoPlayer ?: return
        val group = player.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    fun disableTrackType(trackType: Int) {
        val player = _exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, true)
            .build()
    }

    fun clearTrackOverride(trackType: Int) {
        val player = _exoPlayer ?: return
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(trackType, false)
            .clearOverridesOfType(trackType)
            .build()
    }

    fun stopAndClear() {
        emitCheckpointNow()
        reconnectJob?.cancel()
        probeJob?.cancel()
        progressJob?.cancel()
        _exoPlayer?.stop()
        _exoPlayer?.clearMediaItems()
        iptvHttp.cancelStreamCalls()
        _state.value = PlayerUiState(aspectMode = _state.value.aspectMode)
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        checkpointCounter = 0
        progressJob = scope.launch {
            while (isActive) {
                val player = _exoPlayer
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.coerceAtLeast(0L)
                    val cur = _state.value
                    // Only emit when position/duration actually changed to avoid unnecessary recompositions
                    if (cur.positionMs != pos || cur.durationMs != dur) {
                        _state.value = cur.copy(positionMs = pos, durationMs = dur)
                    }
                    checkpointCounter++
                    if (checkpointCounter >= 10) {
                        checkpointCounter = 0
                        emitCheckpointNow()
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun emitCheckpointNow() {
        val req = _state.value.currentRequest ?: return
        val pos = _exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
        val dur = _exoPlayer?.duration?.coerceAtLeast(0L) ?: _state.value.durationMs
        if (req.mediaType == MediaType.LIVE || pos > 2000L) {
            onProgressCheckpoint?.invoke(req, pos, dur)
        }
    }

    private fun parseTracks(tracks: Tracks) {
        val subs = mutableListOf<TrackOption>()
        val audio = mutableListOf<TrackOption>()
        val video = mutableListOf<TrackOption>()

        tracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val format = group.getTrackFormat(tIdx)
                val selected = group.isTrackSelected(tIdx)
                when (group.type) {
                    C.TRACK_TYPE_TEXT -> {
                        val name = format.label ?: format.language?.uppercase() ?: "Subtitle ${subs.size + 1}"
                        subs.add(TrackOption("s_${gIdx}_$tIdx", name, gIdx, tIdx, C.TRACK_TYPE_TEXT, selected))
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        val lang = format.language?.uppercase()
                        val name = format.label ?: listOfNotNull(lang, format.codecs).joinToString(" · ")
                            .ifBlank { "Audio ${audio.size + 1}" }
                        audio.add(TrackOption("a_${gIdx}_$tIdx", name, gIdx, tIdx, C.TRACK_TYPE_AUDIO, selected))
                    }
                    C.TRACK_TYPE_VIDEO -> {
                        val res = if (format.height > 0) "${format.height}p" else "Video ${video.size + 1}"
                        val fps = if (format.frameRate > 0f) " · ${format.frameRate.toInt()}fps" else ""
                        video.add(TrackOption("v_${gIdx}_$tIdx", "$res$fps", gIdx, tIdx, C.TRACK_TYPE_VIDEO, selected))
                    }
                }
            }
        }

        _state.value = _state.value.copy(
            subtitleTracks = subs,
            audioTracks = audio,
            videoTracks = video
        )
    }

    private fun releaseInternal() {
        reconnectJob?.cancel()
        probeJob?.cancel()
        progressJob?.cancel()
        _exoPlayer?.removeListener(playerListener)
        _exoPlayer?.release()
        _exoPlayer = null
    }

    fun release() {
        emitCheckpointNow()
        releaseInternal()
    }
}
