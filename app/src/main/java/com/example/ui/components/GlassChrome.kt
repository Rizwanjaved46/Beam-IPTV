package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalMovies
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.AccountProfile
import com.example.ui.theme.LocalBeamGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BeamTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home, Icons.Rounded.Home),
    LIVE_TV("Live TV", Icons.Rounded.Sensors, Icons.Rounded.Sensors),
    MOVIES("Movies", Icons.Rounded.LocalMovies, Icons.Rounded.LocalMovies),
    SERIES("Series", Icons.Rounded.Subscriptions, Icons.Rounded.Subscriptions),
    FAVORITES("Favorites", Icons.Rounded.Star, Icons.Rounded.Star)
}

@Composable
fun Modifier.glassPanel(
    cornerRadius: Dp = 16.dp,
    strongBorder: Boolean = false
): Modifier {
    val glass = LocalBeamGlass.current
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    glass.panelSurface.copy(alpha = (glass.panelSurface.alpha + 0.08f).coerceAtMost(0.95f)),
                    glass.panelSurface
                )
            ),
            shape = shape
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (strongBorder) 0.42f else 0.30f),
                    if (strongBorder) glass.borderStrong else glass.borderSubtle,
                    Color.White.copy(alpha = 0.12f)
                )
            ),
            shape = shape
        )
}

/**
 * Liquid Glass navigation rail:
 * - Smoothly animates between full width (172.dp with labels) and compact icon rail (64.dp)
 * - Glossy top specular sheen + crisp gradient rim border
 * - Rounded icons with liquid-glass translucent lens bubbles for active tabs
 */
@Composable
fun BeamNavigationRail(
    selectedTab: BeamTab,
    isSettingsActive: Boolean,
    expanded: Boolean,
    isSyncing: Boolean,
    onToggleExpand: () -> Unit,
    onSelectTab: (BeamTab) -> Unit,
    onRefreshDb: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    val shape = RoundedCornerShape(26.dp)

    val railWidth by animateDpAsState(
        targetValue = if (expanded) 172.dp else 64.dp,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "railWidth"
    )

    val railBrush = Brush.verticalGradient(
        colors = listOf(
            glass.railTop.copy(alpha = 0.72f),
            glass.railMid.copy(alpha = 0.64f),
            glass.railBottom.copy(alpha = 0.74f)
        )
    )
    val rimBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.50f),
            Color.White.copy(alpha = 0.18f),
            glass.linkCyan.copy(alpha = 0.25f)
        )
    )

    Column(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = glass.accentGlow.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(railBrush, shape)
            .drawWithContent {
                drawContent()
                // Subtle top liquid-glass specular sheen
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.28f
                    ),
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size(size.width - 2.dp.toPx(), size.height * 0.28f),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
            }
            .border(1.dp, rimBrush, shape)
            .padding(vertical = 4.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top branded logo header (tap to expand/collapse rail)
        RailBrandHeader(
            expanded = expanded,
            onClick = onToggleExpand
        )

        Spacer(Modifier.height(2.dp))

        // Show primary tabs (Home, Live TV, Movies, Series, Favorites) without scrolling on 412dp landscape
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            listOf(
                BeamTab.HOME,
                BeamTab.LIVE_TV,
                BeamTab.MOVIES,
                BeamTab.SERIES,
                BeamTab.FAVORITES
            ).forEach { tab ->
                val isSelected = !isSettingsActive && selectedTab == tab
                RailItemButton(
                    icon = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                    label = tab.label,
                    selected = isSelected,
                    expanded = expanded,
                    testTag = "rail_tab_${tab.name.lowercase()}",
                    onClick = { onSelectTab(tab) }
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 3.dp, horizontal = if (expanded) 8.dp else 8.dp),
            color = Color.White.copy(alpha = 0.22f)
        )

        RailItemButton(
            icon = Icons.Rounded.Sync,
            label = if (isSyncing) "Syncing..." else stringResource(R.string.nav_refresh_db),
            selected = false,
            expanded = expanded,
            iconTint = if (isSyncing) glass.linkCyan else glass.textPrimary,
            testTag = "rail_refresh_db_button",
            onClick = onRefreshDb
        )

        RailItemButton(
            icon = Icons.Rounded.Tune,
            label = stringResource(R.string.nav_settings),
            selected = isSettingsActive,
            expanded = expanded,
            testTag = "rail_settings_button",
            onClick = onOpenSettings
        )
    }
}

@Composable
private fun RailBrandHeader(
    expanded: Boolean,
    onClick: () -> Unit
) {
    val glass = LocalBeamGlass.current
    val pillShape = RoundedCornerShape(22.dp)
    val contentDesc = if (expanded) {
        stringResource(R.string.cd_collapse_menu)
    } else {
        stringResource(R.string.cd_expand_menu)
    }

    Box(
        modifier = Modifier
            .testTag("rail_expand_button")
            .fillMaxWidth()
            .height(48.dp)
            .clip(pillShape)
            .background(
                if (glass.isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.45f),
                pillShape
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        if (glass.isDark) Color.White.copy(alpha = 0.34f) else glass.borderStrong,
                        glass.linkCyan.copy(alpha = if (glass.isDark) 0.28f else 0.45f)
                    )
                ),
                shape = pillShape
            )
            .tvClickable(shape = pillShape, focusedScale = 1.03f, onClick = onClick)
            .padding(horizontal = if (expanded) 7.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(10.dp),
                        ambientColor = glass.linkCyan.copy(alpha = 0.45f),
                        spotColor = glass.accentGlow.copy(alpha = 0.45f)
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.75.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.beam_logo_mark),
                    contentDescription = contentDesc,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) + expandHorizontally(tween(340, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkHorizontally(tween(280, easing = FastOutSlowInEasing))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = 14.sp
                            ),
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "by ${stringResource(R.string.credit_author)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                lineHeight = 11.sp
                            ),
                            color = if (glass.isDark) glass.linkCyan.copy(alpha = 0.88f) else glass.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuOpen,
                        contentDescription = null,
                        tint = glass.textPrimary.copy(alpha = 0.82f),
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RailItemButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    isHeader: Boolean = false,
    iconTint: Color? = null,
    testTag: String,
    onClick: () -> Unit
) {
    val glass = LocalBeamGlass.current
    val pillShape = RoundedCornerShape(22.dp)

    val activeFill = Brush.verticalGradient(
        colors = listOf(
            glass.accent.copy(alpha = 0.95f),
            glass.accentGlow.copy(alpha = 0.85f)
        )
    )
    val inactiveBubbleFill = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.14f),
            Color.White.copy(alpha = 0.04f)
        )
    )
    val activeBorder = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.65f),
            glass.linkCyan.copy(alpha = 0.55f),
            Color.White.copy(alpha = 0.18f)
        )
    )
    val idleBorder = Color.White.copy(alpha = if (isHeader) 0.24f else 0.12f)

    Box(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .height(42.dp)
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = pillShape,
                        ambientColor = glass.accentGlow,
                        spotColor = glass.accentGlow
                    )
                } else Modifier
            )
            .clip(pillShape)
            .then(
                if (selected) {
                    Modifier
                        .background(activeFill, pillShape)
                        .border(1.dp, activeBorder, pillShape)
                } else {
                    Modifier
                        .background(
                            color = if (isHeader) Color.White.copy(alpha = 0.10f) else Color.Transparent,
                            shape = pillShape
                        )
                        .border(
                            width = if (isHeader) 1.dp else 0.dp,
                            color = if (isHeader) idleBorder else Color.Transparent,
                            shape = pillShape
                        )
                }
            )
            .tvClickable(shape = pillShape, focusedScale = 1.025f, onClick = onClick)
            .padding(horizontal = if (expanded) 10.dp else 0.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        // Liquid-glass inner glossy highlight bar on active pill
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.34f), Color.Transparent)
                        )
                    )
            )
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            // Circular liquid-glass lens around the icon itself
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .then(
                        if (!selected && !isHeader) {
                            Modifier
                                .background(inactiveBubbleFill, CircleShape)
                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint ?: if (selected) Color.White else glass.textPrimary.copy(alpha = 0.92f),
                    modifier = Modifier.size(19.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) + expandHorizontally(tween(340, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkHorizontally(tween(280, easing = FastOutSlowInEasing))
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected || isHeader) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) Color.White else glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp)
                )
            }
        }
    }
}

@Composable
fun BeamTopHeaderBar(
    account: AccountProfile,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalBeamGlass.current
    val pillShape = RoundedCornerShape(22.dp)
    val expiryText = formatAccountStatus(account)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(pillShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        glass.headerSurface.copy(alpha = (glass.headerSurface.alpha + 0.14f).coerceAtMost(0.9f)),
                        glass.headerSurface
                    )
                ),
                pillShape
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.40f),
                        glass.borderStrong,
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shape = pillShape
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Global search pill
        Row(
            modifier = Modifier
                .testTag("header_search_pill")
                .weight(1f, fill = false)
                .width(300.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(glass.searchFill)
                .border(1.dp, glass.borderSubtle, RoundedCornerShape(17.dp))
                .tvClickable(shape = RoundedCornerShape(17.dp), focusedScale = 1.02f, onClick = onOpenSearch)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = glass.linkCyan.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.search_placeholder),
                style = MaterialTheme.typography.bodyMedium,
                color = glass.textPlaceholder,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Live account status pill
            val isActive = account.isConfigured && !account.status.equals("Expired", ignoreCase = true)
            val statusColor = if (isActive) glass.statusGreen else glass.textSecondary
            val statusFill = if (isActive) glass.statusGreenFill else glass.searchFill
            Row(
                modifier = Modifier
                    .testTag("header_account_status_pill")
                    .height(30.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(statusFill)
                    .border(1.dp, statusColor, RoundedCornerShape(15.dp))
                    .tvClickable(shape = RoundedCornerShape(15.dp), focusedScale = 1.04f, onClick = onOpenAccount)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = expiryText,
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textPrimary,
                    maxLines = 1
                )
            }

            // Liquid-glass account avatar button
            Box(
                modifier = Modifier
                    .testTag("header_account_avatar")
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(glass.linkCyan.copy(alpha = 0.55f), glass.accent)
                        ),
                        CircleShape
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                    .tvClickable(shape = CircleShape, focusedScale = 1.08f, onClick = onOpenAccount),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = account.avatarLetter,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun QualityBadge(tag: String, modifier: Modifier = Modifier) {
    if (tag.isBlank()) return
    val glass = LocalBeamGlass.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, glass.badgeBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.labelSmall,
            color = glass.linkCyan
        )
    }
}

@Composable
fun LiveBadge(label: String = stringResource(R.string.live_badge), modifier: Modifier = Modifier) {
    val glass = LocalBeamGlass.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(glass.liveRed)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
fun CatchUpBadge(modifier: Modifier = Modifier) {
    val glass = LocalBeamGlass.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(glass.accent.copy(alpha = 0.25f))
            .border(1.dp, glass.linkCyan, RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.catchup_badge),
            style = MaterialTheme.typography.labelSmall,
            color = glass.linkCyan
        )
    }
}

fun formatAccountStatus(account: AccountProfile): String {
    if (!account.isConfigured) return "Connect account"
    val dateLabel = if (account.expiryEpochSec > 0L) {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        fmt.format(Date(account.expiryEpochSec * 1000L))
    } else {
        "Active"
    }
    return "$dateLabel · ${account.activeConnections}/${account.maxConnections}"
}
