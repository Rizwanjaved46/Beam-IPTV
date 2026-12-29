package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.local.LiveChannelEntity
import com.example.data.local.MediaType
import com.example.player.PlayerAspectMode
import com.example.player.PlayerUiState
import com.example.player.StreamPlayerController
import com.example.player.TrackOption
import com.example.ui.components.CatchUpBadge
import com.example.ui.components.LiveBadge
import com.example.ui.components.QualityBadge
import com.example.ui.components.tvClickable
import com.example.ui.theme.LocalBeamGlass
import kotlinx.coroutines.delay

private enum class PlayerMenuType {
    NONE,
    CHANNELS,
    SUBTITLES,
    AUDIO,
    QUALITY,
    ASPECT
}

@Composable
fun FullscreenPlayerScreen(
    playerState: PlayerUiState,
    playerController: StreamPlayerController,
    channels: List<LiveChannelEntity>,
    isFavorite: Boolean,
    isInPipMode: Boolean,
    onExit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onStepChannel: (Int) -> Unit,
    onSelectChannel: (LiveChannelEntity) -> Unit,
    onEnterPip: () -> Unit
) {
    BackHandler(onBack = onExit)
    val glass = LocalBeamGlass.current
    val context = LocalContext.current
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var controlsVisible by remember { mutableStateOf(true) }
    var activeMenu by remember { mutableStateOf(PlayerMenuType.NONE) }
    var isSeeking by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    // Brightness state (restores original window brightness on exit)
    val initialBrightness = remember {
        activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.65f
    }
    var brightness by remember { mutableFloatStateOf(initialBrightness) }
    var volume by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
        )
    }
    var draggingBrightness by remember { mutableStateOf(false) }
    var draggingVolume by remember { mutableStateOf(false) }
    var brightnessHudVisible by remember { mutableStateOf(false) }
    var volumeHudVisible by remember { mutableStateOf(false) }
    var brightnessHudTick by remember { mutableIntStateOf(0) }
    var volumeHudTick by remember { mutableIntStateOf(0) }
    var lastAppliedVolumeStep by remember {
        mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    val applyBrightness: (Float) -> Unit = { raw ->
        val clamped = raw.coerceIn(0.05f, 1f)
        brightness = clamped
        brightnessHudVisible = true
        brightnessHudTick++
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
    }

    val applyVolume: (Float) -> Unit = { raw ->
        val clamped = raw.coerceIn(0f, 1f)
        volume = clamped
        volumeHudVisible = true
        volumeHudTick++
        val step = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        if (step != lastAppliedVolumeStep) {
            lastAppliedVolumeStep = step
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
        }
    }

    LaunchedEffect(brightnessHudVisible, draggingBrightness, brightnessHudTick) {
        if (brightnessHudVisible && !draggingBrightness) {
            delay(1100L)
            brightnessHudVisible = false
        }
    }
    LaunchedEffect(volumeHudVisible, draggingVolume, volumeHudTick) {
        if (volumeHudVisible && !draggingVolume) {
            delay(1100L)
            volumeHudVisible = false
        }
    }

    // Double-tap seek ripple state (cumulative ±10s like Netflix / YouTube)
    var seekRippleSide by remember { mutableIntStateOf(0) } // -1 = left rewind, +1 = right forward, 0 = hidden
    var seekRippleSeconds by remember { mutableIntStateOf(0) }
    var seekRippleTick by remember { mutableIntStateOf(0) }
    var seekRippleOffset by remember { mutableStateOf(Offset.Unspecified) }
    val seekRippleProgress = remember { Animatable(0f) }

    val triggerDoubleTapSeek: (Int, Offset) -> Unit = { side, tapPos ->
        val deltaMs = if (side < 0) -10_000L else 10_000L
        playerController.seekBy(deltaMs)
        seekRippleSeconds = if (seekRippleSide == side && seekRippleProgress.value < 0.95f) {
            seekRippleSeconds + 10
        } else {
            10
        }
        seekRippleSide = side
        seekRippleOffset = tapPos
        seekRippleTick++
        interactionTick++
    }

    LaunchedEffect(seekRippleTick) {
        if (seekRippleTick > 0) {
            seekRippleProgress.snapTo(0f)
            seekRippleProgress.animateTo(1f, tween(durationMillis = 560, easing = FastOutSlowInEasing))
            delay(220L)
            seekRippleSide = 0
            seekRippleSeconds = 0
        }
    }

    DisposableEffect(Unit) {
        val original = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = original
                win.attributes = lp
            }
        }
    }

    val req = playerState.currentRequest
    val isLive = req?.mediaType == MediaType.LIVE && !req.isCatchUp

    // 4-second Netflix-style auto-hide timer (pauses when paused, seeking, menu open, dragging, or error)
    LaunchedEffect(
        controlsVisible,
        interactionTick,
        playerState.isPlaying,
        isSeeking,
        draggingBrightness,
        draggingVolume,
        activeMenu,
        playerState.errorMessage
    ) {
        if (controlsVisible && playerState.isPlaying && !isSeeking && !draggingBrightness && !draggingVolume &&
            activeMenu == PlayerMenuType.NONE && playerState.errorMessage == null
        ) {
            delay(4000L)
            controlsVisible = false
        }
    }

    val rootFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { rootFocusRequester.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Back, Key.Escape -> {
                        if (activeMenu != PlayerMenuType.NONE) {
                            activeMenu = PlayerMenuType.NONE
                            true
                        } else {
                            false
                        }
                    }
                    Key.MediaPlayPause -> {
                        playerController.togglePlayPause()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    Key.MediaPlay -> {
                        if (!playerState.isPlaying) playerController.togglePlayPause()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    Key.MediaPause -> {
                        if (playerState.isPlaying) playerController.togglePlayPause()
                        controlsVisible = true
                        interactionTick++
                        true
                    }
                    Key.ChannelUp -> {
                        if (isLive) {
                            onStepChannel(1)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.ChannelDown -> {
                        if (isLive) {
                            onStepChannel(-1)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.DirectionUp -> {
                        if (activeMenu == PlayerMenuType.NONE && !controlsVisible) {
                            if (isLive) onStepChannel(-1)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.DirectionDown -> {
                        if (activeMenu == PlayerMenuType.NONE && !controlsVisible) {
                            if (isLive) onStepChannel(1)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (activeMenu == PlayerMenuType.NONE && !controlsVisible && !isLive) {
                            playerController.seekBy(-10_000L)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.DirectionRight -> {
                        if (activeMenu == PlayerMenuType.NONE && !controlsVisible && !isLive) {
                            playerController.seekBy(10_000L)
                            controlsVisible = true
                            interactionTick++
                            true
                        } else false
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            interactionTick++
                            true
                        } else {
                            interactionTick++
                            false
                        }
                    }
                    else -> false
                }
            }
    ) {
        // Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = playerController.exoPlayer
                    resizeMode = playerState.aspectMode.resizeMode
                }
            },
            update = { view ->
                view.player = playerController.exoPlayer
                view.resizeMode = playerState.aspectMode.resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        if (playerState.isBuffering && playerState.errorMessage == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(color = glass.seekBarRed, strokeWidth = 3.dp)
                if (!playerState.statusNotice.isNullOrBlank()) {
                    Text(
                        text = playerState.statusNotice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }
        }

        // Error card
        if (playerState.errorMessage != null && !isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .border(1.dp, glass.liveRed, RoundedCornerShape(18.dp))
                    .clickable(enabled = false) {}
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Playback Error", style = MaterialTheme.typography.titleMedium, color = glass.liveRed)
                Text(playerState.errorMessage, style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Row(
                    modifier = Modifier
                        .testTag("player_retry_button")
                        .clip(RoundedCornerShape(20.dp))
                        .background(glass.seekBarRed)
                        .tvClickable(shape = RoundedCornerShape(20.dp), focusedScale = 1.05f) { playerController.retry() }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Retry Stream", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        // Fullscreen Left (Brightness + Rewind) & Right (Volume + Forward) gesture zones
        if (!isInPipMode) {
            val toggleControls: () -> Unit = {
                if (activeMenu != PlayerMenuType.NONE) {
                    activeMenu = PlayerMenuType.NONE
                } else {
                    controlsVisible = !controlsVisible
                    interactionTick++
                }
            }
            Row(modifier = Modifier.fillMaxSize()) {
                var leftZoneHeight by remember { mutableFloatStateOf(1f) }
                Box(
                    modifier = Modifier
                        .weight(0.5f)
                        .fillMaxHeight()
                        .onSizeChanged { leftZoneHeight = it.height.toFloat().coerceAtLeast(1f) }
                        .pointerInput(isLive, activeMenu) {
                            detectTapGestures(
                                onTap = { toggleControls() },
                                onDoubleTap = { offset ->
                                    if (!isLive) triggerDoubleTapSeek(-1, offset)
                                    else toggleControls()
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    draggingBrightness = true
                                    brightnessHudVisible = true
                                    brightnessHudTick++
                                },
                                onDragEnd = { draggingBrightness = false },
                                onDragCancel = { draggingBrightness = false },
                                onVerticalDrag = { _, dragAmount ->
                                    val delta = -dragAmount / (leftZoneHeight * 0.65f)
                                    applyBrightness(brightness + delta)
                                }
                            )
                        }
                )
                var rightZoneHeight by remember { mutableFloatStateOf(1f) }
                Box(
                    modifier = Modifier
                        .weight(0.5f)
                        .fillMaxHeight()
                        .onSizeChanged { rightZoneHeight = it.height.toFloat().coerceAtLeast(1f) }
                        .pointerInput(isLive, activeMenu) {
                            detectTapGestures(
                                onTap = { toggleControls() },
                                onDoubleTap = { offset ->
                                    if (!isLive) triggerDoubleTapSeek(1, offset)
                                    else toggleControls()
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    draggingVolume = true
                                    volumeHudVisible = true
                                    volumeHudTick++
                                },
                                onDragEnd = { draggingVolume = false },
                                onDragCancel = { draggingVolume = false },
                                onVerticalDrag = { _, dragAmount ->
                                    val delta = -dragAmount / (rightZoneHeight * 0.65f)
                                    applyVolume(volume + delta)
                                }
                            )
                        }
                )
            }
        }

        // Expanding Ripple Feedback Overlay for Double-Tap ±10s Seek
        if (!isInPipMode && seekRippleSide != 0) {
            val isForward = seekRippleSide > 0
            val p = seekRippleProgress.value
            val alpha = (1f - p * p).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.48f)
                    .fillMaxHeight()
                    .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseCenter = if (seekRippleOffset != Offset.Unspecified) {
                        Offset(
                            x = seekRippleOffset.x.coerceIn(0f, size.width),
                            y = seekRippleOffset.y.coerceIn(0f, size.height)
                        )
                    } else {
                        Offset(size.width * 0.5f, size.height * 0.5f)
                    }
                    val maxRadius = size.maxDimension * 0.92f
                    // Soft curved zone glow
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f * alpha),
                        radius = size.height * 0.72f,
                        center = Offset(if (isForward) size.width * 1.12f else -size.width * 0.12f, size.height * 0.5f)
                    )
                    // Expanding tap ripple burst
                    drawCircle(
                        color = Color.White.copy(alpha = 0.28f * alpha),
                        radius = (24.dp.toPx() + maxRadius * p),
                        center = baseCenter
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isForward) Icons.Filled.FastForward else Icons.Filled.FastRewind,
                        contentDescription = if (isForward) "Forward $seekRippleSeconds seconds" else "Rewind $seekRippleSeconds seconds",
                        tint = Color.White.copy(alpha = (alpha + 0.18f).coerceAtMost(1f)),
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "${if (isForward) "+" else "-"}${seekRippleSeconds}s",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = (alpha + 0.2f).coerceAtMost(1f))
                    )
                }
            }
        }

        // Fullscreen Overlay Controls (hidden in PiP mode)
        AnimatedVisibility(
            visible = controlsVisible && !isInPipMode,
            enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(340, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.82f)
                            )
                        )
                    )
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onExit, modifier = Modifier.testTag("player_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = req?.title.orEmpty(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isLive) LiveBadge()
                                if (req?.isCatchUp == true) CatchUpBadge()
                                if (!req?.qualityTag.isNullOrBlank()) QualityBadge(req.qualityTag)
                            }
                            Text(
                                text = "${req?.subtitle.orEmpty()} · ${playerState.activeFormatLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1
                            )
                        }
                    }

                    if (isLive && channels.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .testTag("player_channels_dropdown_button")
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.16f))
                                .tvClickable(shape = RoundedCornerShape(18.dp), focusedScale = 1.05f) {
                                    activeMenu = if (activeMenu == PlayerMenuType.CHANNELS) PlayerMenuType.NONE else PlayerMenuType.CHANNELS
                                    interactionTick++
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.List, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Channels ▾", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }

                // Center Transport Buttons (Prev/-10s, 72.dp Play/Pause, Next/+10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isLive) onStepChannel(-1) else playerController.seekBy(-10_000L)
                            interactionTick++
                        },
                        modifier = Modifier.size(52.dp).testTag("player_prev_button")
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Filled.SkipPrevious else Icons.Filled.Replay10,
                            contentDescription = if (isLive) "Previous channel" else "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .testTag("player_play_pause_button")
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .tvClickable(shape = CircleShape, focusedScale = 1.08f) {
                                playerController.togglePlayPause()
                                interactionTick++
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            if (isLive) onStepChannel(1) else playerController.seekBy(10_000L)
                            interactionTick++
                        },
                        modifier = Modifier.size(52.dp).testTag("player_next_button")
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Filled.SkipNext else Icons.Filled.Forward10,
                            contentDescription = if (isLive) "Next channel" else "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Controls Block (zero-overlap popovers render ABOVE seek bar)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Popover Menu (intercepts clicks so taps don't bleed through)
                    AnimatedVisibility(
                        visible = activeMenu != PlayerMenuType.NONE,
                        enter = fadeIn(tween(200)) + scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.96f),
                        exit = fadeOut(tween(150)) + scaleOut(tween(160), targetScale = 0.97f)
                    ) {
                        PlayerPopoverMenu(
                            menuType = activeMenu,
                            playerState = playerState,
                            channels = channels,
                            onSelectTrack = { track ->
                                playerController.selectTrack(track)
                                activeMenu = PlayerMenuType.NONE
                            },
                            onAutoTrack = { trackType ->
                                playerController.clearTrackOverride(trackType)
                                activeMenu = PlayerMenuType.NONE
                            },
                            onDisableSubtitles = {
                                playerController.disableTrackType(C.TRACK_TYPE_TEXT)
                                activeMenu = PlayerMenuType.NONE
                            },
                            onSelectAspect = { mode ->
                                playerController.setAspectMode(mode)
                                activeMenu = PlayerMenuType.NONE
                            },
                            onSelectChannel = { ch ->
                                onSelectChannel(ch)
                                activeMenu = PlayerMenuType.NONE
                            }
                        )
                    }

                    // Netflix-style #E50914 Seek Bar (hidden/static for pure live streams)
                    if (!isLive && playerState.durationMs > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = formatDuration(playerState.positionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Slider(
                                value = playerState.positionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat()),
                                onValueChange = { pos ->
                                    isSeeking = true
                                    interactionTick++
                                    playerController.seekTo(pos.toLong())
                                },
                                onValueChangeFinished = { isSeeking = false },
                                valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = glass.seekBarRed,
                                    activeTrackColor = glass.seekBarRed,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier.weight(1f).testTag("player_seek_bar")
                            )
                            Text(
                                text = formatDuration(playerState.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(glass.seekBarRed)
                        )
                    }

                    // Bottom Action Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerActionButton(
                            icon = Icons.Filled.ClosedCaption,
                            label = "Subtitles",
                            active = activeMenu == PlayerMenuType.SUBTITLES,
                            onClick = {
                                activeMenu = if (activeMenu == PlayerMenuType.SUBTITLES) PlayerMenuType.NONE else PlayerMenuType.SUBTITLES
                                interactionTick++
                            }
                        )
                        PlayerActionButton(
                            icon = Icons.Filled.Audiotrack,
                            label = "Audio",
                            active = activeMenu == PlayerMenuType.AUDIO,
                            onClick = {
                                activeMenu = if (activeMenu == PlayerMenuType.AUDIO) PlayerMenuType.NONE else PlayerMenuType.AUDIO
                                interactionTick++
                            }
                        )
                        PlayerActionButton(
                            icon = Icons.Filled.HighQuality,
                            label = "Quality",
                            active = activeMenu == PlayerMenuType.QUALITY,
                            onClick = {
                                activeMenu = if (activeMenu == PlayerMenuType.QUALITY) PlayerMenuType.NONE else PlayerMenuType.QUALITY
                                interactionTick++
                            }
                        )
                        PlayerActionButton(
                            icon = Icons.Filled.AspectRatio,
                            label = playerState.aspectMode.label,
                            active = activeMenu == PlayerMenuType.ASPECT,
                            onClick = {
                                activeMenu = if (activeMenu == PlayerMenuType.ASPECT) PlayerMenuType.NONE else PlayerMenuType.ASPECT
                                interactionTick++
                            }
                        )
                        PlayerActionButton(
                            icon = Icons.Filled.PictureInPictureAlt,
                            label = "PiP",
                            active = false,
                            onClick = onEnterPip
                        )
                        PlayerActionButton(
                            icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            label = "Favorite",
                            active = isFavorite,
                            tintOverride = if (isFavorite) glass.liveRed else null,
                            onClick = {
                                onToggleFavorite()
                                interactionTick++
                            }
                        )
                    }
                }
            }
        }

        // Netflix-style borderless Brightness bar (left edge — shows while controls visible or swiping)
        AnimatedVisibility(
            visible = !isInPipMode && (controlsVisible || brightnessHudVisible),
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(320, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 26.dp)
        ) {
            val briIcon = when {
                brightness < 0.34f -> Icons.Filled.BrightnessLow
                brightness < 0.68f -> Icons.Filled.BrightnessMedium
                else -> Icons.Filled.BrightnessHigh
            }
            NetflixEdgeBar(
                contentDescription = "Brightness",
                icon = briIcon,
                value = brightness,
                showPercent = draggingBrightness || brightnessHudVisible,
                onDragStart = {
                    draggingBrightness = true
                    brightnessHudVisible = true
                    brightnessHudTick++
                    interactionTick++
                },
                onDragEnd = { draggingBrightness = false },
                onValueChange = { v ->
                    interactionTick++
                    applyBrightness(v)
                }
            )
        }

        // Netflix-style borderless Volume bar (right edge — shows while controls visible or swiping)
        AnimatedVisibility(
            visible = !isInPipMode && (controlsVisible || volumeHudVisible),
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(320, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 26.dp)
        ) {
            val volIcon = when {
                volume <= 0.01f -> Icons.AutoMirrored.Filled.VolumeOff
                volume < 0.50f -> Icons.AutoMirrored.Filled.VolumeDown
                else -> Icons.AutoMirrored.Filled.VolumeUp
            }
            NetflixEdgeBar(
                contentDescription = "Volume",
                icon = volIcon,
                value = volume,
                showPercent = draggingVolume || volumeHudVisible,
                onDragStart = {
                    draggingVolume = true
                    volumeHudVisible = true
                    volumeHudTick++
                    interactionTick++
                },
                onDragEnd = { draggingVolume = false },
                onValueChange = { v ->
                    interactionTick++
                    applyVolume(v)
                }
            )
        }
    }
}

@Composable
private fun NetflixEdgeBar(
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: Float,
    showPercent: Boolean,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val smoothValue by animateFloatAsState(
        targetValue = value.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "netflixEdgeBarFill"
    )
    var trackHeightPx by remember { mutableFloatStateOf(1f) }

    Column(
        modifier = modifier
            .width(48.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val yFraction = 1f - (offset.y / trackHeightPx).coerceIn(0f, 1f)
                    onValueChange(yFraction)
                }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { onDragStart() },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val yFraction = 1f - (change.position.y / trackHeightPx).coerceIn(0f, 1f)
                        onValueChange(yFraction)
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier
                .size(20.dp)
                .shadow(4.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
        )

        Box(
            modifier = Modifier
                .height(148.dp)
                .width(4.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .shadow(4.dp, RoundedCornerShape(50), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.24f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(smoothValue.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
            )
        }

        AnimatedVisibility(
            visible = showPercent,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220))
        ) {
            Text(
                text = "${(smoothValue * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    val glass = LocalBeamGlass.current
    val tint = tintOverride ?: if (active) glass.linkCyan else Color.White
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .tvClickable(shape = RoundedCornerShape(16.dp), focusedScale = 1.05f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
private fun PlayerPopoverMenu(
    menuType: PlayerMenuType,
    playerState: PlayerUiState,
    channels: List<LiveChannelEntity>,
    onSelectTrack: (TrackOption) -> Unit,
    onAutoTrack: (Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectAspect: (PlayerAspectMode) -> Unit,
    onSelectChannel: (LiveChannelEntity) -> Unit
) {
    val glass = LocalBeamGlass.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xE60A1038))
            .border(1.dp, glass.borderStrong, RoundedCornerShape(16.dp))
            .clickable(enabled = false) {}
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val title = when (menuType) {
            PlayerMenuType.CHANNELS -> "Switch Channel"
            PlayerMenuType.SUBTITLES -> "Subtitles"
            PlayerMenuType.AUDIO -> "Audio Tracks"
            PlayerMenuType.QUALITY -> "Video Quality"
            PlayerMenuType.ASPECT -> "Aspect Ratio"
            PlayerMenuType.NONE -> ""
        }
        Text(title, style = MaterialTheme.typography.titleSmall, color = glass.linkCyan)

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxHeight()
        ) {
            when (menuType) {
                PlayerMenuType.CHANNELS -> {
                    items(channels.take(80), key = { it.streamId }) { ch ->
                        val active = ch.streamId.toString() == playerState.currentRequest?.contentId
                        PopoverRow(
                            text = "${ch.num} · ${ch.name}",
                            selected = active,
                            onClick = { onSelectChannel(ch) }
                        )
                    }
                }
                PlayerMenuType.SUBTITLES -> {
                    item { PopoverRow("Off", playerState.subtitleTracks.none { it.selected }, onDisableSubtitles) }
                    items(playerState.subtitleTracks, key = { it.id }) { t ->
                        PopoverRow(t.label, t.selected) { onSelectTrack(t) }
                    }
                }
                PlayerMenuType.AUDIO -> {
                    item { PopoverRow("Auto (Default)", playerState.audioTracks.none { it.selected }) { onAutoTrack(C.TRACK_TYPE_AUDIO) } }
                    items(playerState.audioTracks, key = { it.id }) { t ->
                        PopoverRow(t.label, t.selected) { onSelectTrack(t) }
                    }
                }
                PlayerMenuType.QUALITY -> {
                    item { PopoverRow("Auto Adaptive", playerState.videoTracks.none { it.selected }) { onAutoTrack(C.TRACK_TYPE_VIDEO) } }
                    items(playerState.videoTracks, key = { it.id }) { t ->
                        PopoverRow(t.label, t.selected) { onSelectTrack(t) }
                    }
                }
                PlayerMenuType.ASPECT -> {
                    items(PlayerAspectMode.entries) { mode ->
                        PopoverRow(mode.label, mode == playerState.aspectMode) { onSelectAspect(mode) }
                    }
                }
                PlayerMenuType.NONE -> {}
            }
        }
    }
}

@Composable
private fun PopoverRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val glass = LocalBeamGlass.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) glass.accent else glass.searchFill)
            .tvClickable(shape = RoundedCornerShape(10.dp), focusedScale = 1.02f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Text("Active", style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
