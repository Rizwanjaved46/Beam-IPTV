package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.CategoryEntity
import com.example.data.local.EpisodeEntity
import com.example.data.local.LiveChannelEntity
import com.example.data.local.SeriesEntity
import com.example.data.local.VodEntity
import com.example.ui.CATEGORY_ALL
import com.example.ui.CATEGORY_FAVORITES
import com.example.ui.CatalogSortMode
import com.example.ui.UploadDateFilter
import com.example.ui.components.glassPanel
import com.example.ui.components.tvClickable
import com.example.ui.theme.LocalBeamGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MoviesScreen(
    categories: List<CategoryEntity>,
    selectedCategoryId: String,
    sortMode: CatalogSortMode,
    dateFilter: UploadDateFilter,
    items: List<VodEntity>,
    favoriteIds: Set<String>,
    activeDetail: VodEntity?,
    onSelectCategory: (String) -> Unit,
    onSelectSortMode: (CatalogSortMode) -> Unit,
    onSelectDateFilter: (UploadDateFilter) -> Unit,
    onOpenDetail: (VodEntity) -> Unit,
    onCloseDetail: () -> Unit,
    onPlayVod: (VodEntity) -> Unit,
    onToggleFavorite: (VodEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    AnimatedContent(
        targetState = activeDetail,
        transitionSpec = {
            (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.97f)) togetherWith
                fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        modifier = modifier,
        label = "vodDetailTransition"
    ) { detail ->
        if (detail != null) {
            BackHandler(onBack = onCloseDetail)
            VodDetailView(
                vod = detail,
                isFavorite = favoriteIds.contains(detail.streamId.toString()),
                onBack = onCloseDetail,
                onPlay = { onPlayVod(detail) },
                onToggleFavorite = { onToggleFavorite(detail) }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryChipStrip(
                    categories = categories,
                    selectedCategoryId = selectedCategoryId,
                    onSelectCategory = onSelectCategory
                )
                SortAndDateFilterBar(
                    sortMode = sortMode,
                    dateFilter = dateFilter,
                    resultCount = items.size,
                    onSelectSortMode = onSelectSortMode,
                    onSelectDateFilter = onSelectDateFilter
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth().glassPanel().padding(8.dp)) {
                    if (items.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Movie, null, tint = glass.linkCyan, modifier = Modifier.size(36.dp))
                                Text(
                                    text = if (dateFilter != UploadDateFilter.ALL_DATES) {
                                        "No movies uploaded in the last ${dateFilter.label.lowercase(Locale.US)}"
                                    } else {
                                        "No movies cached yet"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                                if (dateFilter != UploadDateFilter.ALL_DATES) {
                                    PillChip(
                                        label = "Show All Dates",
                                        selected = true,
                                        onClick = { onSelectDateFilter(UploadDateFilter.ALL_DATES) }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 122.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { it.streamId }) { vod ->
                                PosterCard(
                                    title = vod.name,
                                    posterUrl = vod.streamIcon,
                                    rating = vod.rating,
                                    uploadedLabel = formatUploadBadge(vod.added),
                                    isFavorite = favoriteIds.contains(vod.streamId.toString()),
                                    testTag = "movie_card_${vod.streamId}",
                                    onClick = { onOpenDetail(vod) },
                                    onToggleFavorite = { onToggleFavorite(vod) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeriesScreen(
    categories: List<CategoryEntity>,
    selectedCategoryId: String,
    sortMode: CatalogSortMode,
    dateFilter: UploadDateFilter,
    items: List<SeriesEntity>,
    favoriteIds: Set<String>,
    activeDetail: SeriesEntity?,
    episodes: List<EpisodeEntity>,
    onSelectCategory: (String) -> Unit,
    onSelectSortMode: (CatalogSortMode) -> Unit,
    onSelectDateFilter: (UploadDateFilter) -> Unit,
    onOpenDetail: (SeriesEntity) -> Unit,
    onCloseDetail: () -> Unit,
    onPlayEpisode: (SeriesEntity, EpisodeEntity) -> Unit,
    onToggleFavorite: (SeriesEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    AnimatedContent(
        targetState = activeDetail,
        transitionSpec = {
            (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.97f)) togetherWith
                fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        modifier = modifier,
        label = "seriesDetailTransition"
    ) { detail ->
        if (detail != null) {
            BackHandler(onBack = onCloseDetail)
            SeriesDetailView(
                series = detail,
                episodes = episodes,
                isFavorite = favoriteIds.contains(detail.seriesId.toString()),
                onBack = onCloseDetail,
                onPlayEpisode = { ep -> onPlayEpisode(detail, ep) },
                onToggleFavorite = { onToggleFavorite(detail) }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryChipStrip(
                    categories = categories,
                    selectedCategoryId = selectedCategoryId,
                    onSelectCategory = onSelectCategory
                )
                SortAndDateFilterBar(
                    sortMode = sortMode,
                    dateFilter = dateFilter,
                    resultCount = items.size,
                    onSelectSortMode = onSelectSortMode,
                    onSelectDateFilter = onSelectDateFilter
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth().glassPanel().padding(8.dp)) {
                    if (items.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.VideoLibrary, null, tint = glass.linkCyan, modifier = Modifier.size(36.dp))
                                Text(
                                    text = if (dateFilter != UploadDateFilter.ALL_DATES) {
                                        "No series updated in the last ${dateFilter.label.lowercase(Locale.US)}"
                                    } else {
                                        "No series cached yet"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                                if (dateFilter != UploadDateFilter.ALL_DATES) {
                                    PillChip(
                                        label = "Show All Dates",
                                        selected = true,
                                        onClick = { onSelectDateFilter(UploadDateFilter.ALL_DATES) }
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 122.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(items, key = { it.seriesId }) { series ->
                                PosterCard(
                                    title = series.name,
                                    posterUrl = series.cover,
                                    rating = series.rating,
                                    uploadedLabel = formatUploadBadge(series.lastModified),
                                    isFavorite = favoriteIds.contains(series.seriesId.toString()),
                                    testTag = "series_card_${series.seriesId}",
                                    onClick = { onOpenDetail(series) },
                                    onToggleFavorite = { onToggleFavorite(series) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    favoriteLive: List<LiveChannelEntity>,
    favoriteVod: List<VodEntity>,
    favoriteSeries: List<SeriesEntity>,
    onPlayLive: (LiveChannelEntity) -> Unit,
    onOpenVod: (VodEntity) -> Unit,
    onOpenSeries: (SeriesEntity) -> Unit,
    onToggleLiveFav: (LiveChannelEntity) -> Unit,
    onToggleVodFav: (VodEntity) -> Unit,
    onToggleSeriesFav: (SeriesEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    val isEmpty = favoriteLive.isEmpty() && favoriteVod.isEmpty() && favoriteSeries.isEmpty()

    if (isEmpty) {
        Box(modifier = modifier.fillMaxSize().glassPanel(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Star, null, tint = glass.linkCyan, modifier = Modifier.size(40.dp))
                Text("No favorites yet", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Text(
                    text = "Tap the heart icon on any channel, movie, or series to pin it here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (favoriteLive.isNotEmpty()) {
            item {
                Text("Live Channels (${favoriteLive.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(favoriteLive, key = { "fav_l_${it.streamId}" }) { ch ->
                        Row(
                            modifier = Modifier
                                .width(220.dp)
                                .glassPanel(cornerRadius = 12.dp)
                                .clickable { onPlayLive(ch) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${ch.num} · ${ch.name}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onToggleLiveFav(ch) }) {
                                Icon(Icons.Filled.Favorite, stringResource(R.string.cd_favorite), tint = glass.liveRed, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
        if (favoriteVod.isNotEmpty()) {
            item {
                Text("Movies (${favoriteVod.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favoriteVod, key = { "fav_v_${it.streamId}" }) { vod ->
                        Box(Modifier.width(126.dp)) {
                            PosterCard(
                                title = vod.name,
                                posterUrl = vod.streamIcon,
                                rating = vod.rating,
                                isFavorite = true,
                                testTag = "fav_movie_${vod.streamId}",
                                onClick = { onOpenVod(vod) },
                                onToggleFavorite = { onToggleVodFav(vod) }
                            )
                        }
                    }
                }
            }
        }
        if (favoriteSeries.isNotEmpty()) {
            item {
                Text("Series (${favoriteSeries.size})", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favoriteSeries, key = { "fav_s_${it.seriesId}" }) { s ->
                        Box(Modifier.width(126.dp)) {
                            PosterCard(
                                title = s.name,
                                posterUrl = s.cover,
                                rating = s.rating,
                                isFavorite = true,
                                testTag = "fav_series_${s.seriesId}",
                                onClick = { onOpenSeries(s) },
                                onToggleFavorite = { onToggleSeriesFav(s) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortAndDateFilterBar(
    sortMode: CatalogSortMode,
    dateFilter: UploadDateFilter,
    resultCount: Int,
    onSelectSortMode: (CatalogSortMode) -> Unit,
    onSelectDateFilter: (UploadDateFilter) -> Unit
) {
    val glass = LocalBeamGlass.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
            Text(
                text = "Sort:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = glass.textSecondary,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        items(CatalogSortMode.entries) { mode ->
            FilterPill(
                label = mode.label,
                selected = mode == sortMode,
                accentColor = glass.accent,
                onClick = { onSelectSortMode(mode) }
            )
        }
        item {
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }
        item {
            Text(
                text = "Uploaded:",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = glass.textSecondary,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        items(UploadDateFilter.entries) { filter ->
            FilterPill(
                label = filter.label,
                selected = filter == dateFilter,
                accentColor = glass.linkCyan.copy(alpha = 0.85f),
                selectedTextColor = Color(0xFF061326),
                onClick = { onSelectDateFilter(filter) }
            )
        }
        item {
            Text(
                text = "($resultCount)",
                style = MaterialTheme.typography.labelSmall,
                color = glass.textSecondary,
                modifier = Modifier.padding(start = 4.dp, end = 6.dp)
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    selectedTextColor: Color = Color.White,
    onClick: () -> Unit
) {
    val glass = LocalBeamGlass.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accentColor else glass.searchFill)
            .border(
                1.dp,
                if (selected) accentColor else glass.borderSubtle,
                RoundedCornerShape(14.dp)
            )
            .tvClickable(shape = RoundedCornerShape(14.dp), focusedScale = 1.05f, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) selectedTextColor else glass.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun CategoryChipStrip(
    categories: List<CategoryEntity>,
    selectedCategoryId: String,
    onSelectCategory: (String) -> Unit
) {
    val glass = LocalBeamGlass.current
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
            PillChip(
                label = "ALL",
                selected = selectedCategoryId == CATEGORY_ALL,
                onClick = { onSelectCategory(CATEGORY_ALL) }
            )
        }
        item {
            PillChip(
                label = "FAVOURITES",
                selected = selectedCategoryId == CATEGORY_FAVORITES,
                onClick = { onSelectCategory(CATEGORY_FAVORITES) }
            )
        }
        items(categories, key = { it.categoryId }) { cat ->
            PillChip(
                label = "${cat.categoryName} (${cat.itemCount})",
                selected = selectedCategoryId == cat.categoryId,
                onClick = { onSelectCategory(cat.categoryId) }
            )
        }
    }
}

@Composable
private fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val glass = LocalBeamGlass.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) glass.accent else glass.panelSurface)
            .border(1.dp, if (selected) glass.accent else glass.borderSubtle, RoundedCornerShape(17.dp))
            .tvClickable(shape = RoundedCornerShape(17.dp), focusedScale = 1.05f, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) Color.White else glass.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun PosterCard(
    title: String,
    posterUrl: String,
    rating: String,
    uploadedLabel: String = "",
    isFavorite: Boolean,
    testTag: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val glass = LocalBeamGlass.current
    Column(
        modifier = Modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(12.dp))
            .background(glass.searchFill)
            .border(1.dp, glass.borderSubtle, RoundedCornerShape(12.dp))
            .tvClickable(shape = RoundedCornerShape(12.dp), focusedScale = 1.04f, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(Color.Black.copy(alpha = 0.5f))
        ) {
            if (posterUrl.isNotBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (rating.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "★ $rating",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFCD34D)
                    )
                }
            }
            if (uploadedLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xB808142C))
                        .border(0.5.dp, glass.linkCyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = uploadedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = glass.linkCyan
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.align(Alignment.TopEnd).minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = stringResource(R.string.cd_favorite),
                    tint = if (isFavorite) glass.liveRed else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = glass.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

private fun formatUploadBadge(rawEpoch: Long): String {
    if (rawEpoch <= 0L) return ""
    val epochSec = if (rawEpoch > 10_000_000_000L) rawEpoch / 1000L else rawEpoch
    val diffSec = (System.currentTimeMillis() / 1000L) - epochSec
    return when {
        diffSec < 0L -> ""
        diffSec < 3600L -> "Just added"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        diffSec < 7L * 86_400L -> "${diffSec / 86_400L}d ago"
        diffSec < 365L * 86_400L -> SimpleDateFormat("d MMM", Locale.US).format(Date(epochSec * 1000L))
        else -> SimpleDateFormat("MMM yyyy", Locale.US).format(Date(epochSec * 1000L))
    }
}

@Composable
private fun VodDetailView(
    vod: VodEntity,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    Box(modifier = modifier.fillMaxSize().glassPanel(cornerRadius = 18.dp, strongBorder = true)) {
        if (vod.backdropUrl.isNotBlank() || vod.streamIcon.isNotBlank()) {
            AsyncImage(
                model = vod.backdropUrl.ifBlank { vod.streamIcon },
                contentDescription = vod.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(glass.canvas.copy(alpha = 0.95f), glass.canvas.copy(alpha = 0.65f))
                        )
                    )
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = glass.textPrimary)
                    }
                    Text(vod.name, style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary, modifier = Modifier.weight(1f))
                }
                Text(
                    text = listOfNotNull(
                        vod.releaseDate.takeIf { it.isNotBlank() },
                        vod.duration.takeIf { it.isNotBlank() },
                        vod.rating.takeIf { it.isNotBlank() }?.let { "★ $it" }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.linkCyan
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .testTag("vod_detail_play_button")
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(glass.accent)
                            .tvClickable(shape = RoundedCornerShape(20.dp), focusedScale = 1.05f, onClick = onPlay)
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Play / Resume", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.cd_favorite),
                            tint = if (isFavorite) glass.liveRed else glass.textPrimary
                        )
                    }
                }
                if (vod.plot.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(vod.plot, style = MaterialTheme.typography.bodyLarge, color = glass.textPrimary)
                }
                if (vod.director.isNotBlank()) {
                    Text("Director: ${vod.director}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
                if (vod.cast.isNotBlank()) {
                    Text("Cast: ${vod.cast}", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun SeriesDetailView(
    series: SeriesEntity,
    episodes: List<EpisodeEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onPlayEpisode: (EpisodeEntity) -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    val seasons = remember(episodes) { episodes.map { it.seasonNumber }.distinct().sorted() }
    var selectedSeason by remember(seasons) { mutableIntStateOf(seasons.firstOrNull() ?: 1) }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.seasonNumber == selectedSeason }
    }

    Row(
        modifier = modifier.fillMaxSize().glassPanel(cornerRadius = 18.dp, strongBorder = true).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = glass.textPrimary)
                }
                Text(series.name, style = MaterialTheme.typography.titleLarge, color = glass.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        stringResource(R.string.cd_favorite),
                        tint = if (isFavorite) glass.liveRed else glass.textPrimary
                    )
                }
            }
            if (series.plot.isNotBlank()) {
                Text(series.plot, style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
            if (series.cast.isNotBlank()) {
                Text("Cast: ${series.cast}", style = MaterialTheme.typography.bodySmall, color = glass.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (seasons.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(seasons) { s ->
                        PillChip(
                            label = "Season $s",
                            selected = s == selectedSeason,
                            onClick = { selectedSeason = s }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(0.55f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (seasonEpisodes.isEmpty()) {
                item {
                    Text(
                        text = "Loading episodes from server...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                items(seasonEpisodes, key = { it.episodeId }) { ep ->
                    Row(
                        modifier = Modifier
                            .testTag("episode_row_${ep.episodeId}")
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(glass.searchFill)
                            .border(1.dp, glass.borderSubtle, RoundedCornerShape(12.dp))
                            .tvClickable(shape = RoundedCornerShape(12.dp), focusedScale = 1.02f) { onPlayEpisode(ep) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(glass.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PlayArrow, "Play episode", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "E${ep.episodeNumber} · ${ep.title}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ep.duration.isNotBlank() || ep.plot.isNotBlank()) {
                                Text(
                                    text = ep.duration.ifBlank { ep.plot },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
