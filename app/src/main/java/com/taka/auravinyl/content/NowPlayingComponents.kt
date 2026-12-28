package com.taka.auravinyl.content

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.SliderDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.offset
import com.taka.auravinyl.media.AmbientScene
import com.taka.auravinyl.media.AmbientSoundscapeState
import com.taka.auravinyl.media.NowPlayingState
import com.taka.auravinyl.media.SpatialSoundstageMode
import kotlinx.coroutines.delay

/**
 * visionOS-style borderless 44dp circular pure-icon glass button.
 * Selected state flips cleanly to crisp solid white surface + dark glyph (no accent wash or borders);
 * hovering/gazing surfaces a restrained floating tooltip label.
 */
@Composable
internal fun AuraIconCircleButton(
    tooltip: String,
    icon: AuraIconKind? = null,
    glyphText: String? = null,
    selected: Boolean = false,
    accentDotColor: Color? = null,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    var showTooltip by remember { mutableStateOf(false) }
    val tooltipOffsetY = with(LocalDensity.current) { -54.dp.roundToPx() }

    LaunchedEffect(isHovered) {
        if (isHovered) {
            delay(380L)
            showTooltip = true
        } else {
            showTooltip = false
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMedium),
        label = "iconCircleScale"
    )

    val containerBg = when {
        selected -> Color.White.copy(alpha = 0.92f)
        isHovered -> Color.White.copy(alpha = 0.18f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val contentTint = if (selected) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.88f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (enabled) 1f else 0.36f
                }
                .clip(CircleShape)
                .then(if (enabled) Modifier.auraHover() else Modifier)
                .background(containerBg)
                .hoverable(interactionSource = interactionSource, enabled = enabled)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                AuraIcon(icon, tint = contentTint, size = 19.dp)
            } else if (!glyphText.isNullOrBlank()) {
                Text(
                    text = glyphText,
                    color = contentTint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentDotColor)
                )
            }
        }

        if (showTooltip && tooltip.isNotBlank()) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, tooltipOffsetY),
                properties = PopupProperties(focusable = false)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color(0xDD111522))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = tooltip,
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun NowPlayingLeftHeader(
    skyAction: @Composable () -> Unit,
    isDirect: Boolean,
    isDirectLoading: Boolean,
    directStatusLabel: String,
    activeIsPlaying: Boolean,
    hasListenerPermission: Boolean,
    hasActiveSession: Boolean,
    isIdleNowPlaying: Boolean,
    sourceName: String,
    spotifyDisplayName: String?,
    motionCoverEnabled: Boolean,
    isLoadingCanvas: Boolean,
    hasCanvasStream: Boolean,
    accentColor: Color,
    isRoomLightfieldOn: Boolean = false,
    onChooseSource: () -> Unit,
    onToggleMotionCover: () -> Unit,
    onToggleRoomLightfield: () -> Unit = {},
    onEnterCompanionMode: () -> Unit,
) {
    val sourceText = when {
        isDirect && isDirectLoading -> "加载中"
        isDirect -> directStatusLabel.ifBlank { "星弦精选" }
        sourceName=="网易云音乐" || sourceName=="汽水音乐" || (hasActiveSession && !isIdleNowPlaying) -> sourceName
        !spotifyDisplayName.isNullOrBlank() -> spotifyDisplayName
        else -> "星弦精选"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Minimal borderless status indicator
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp)
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClickLabel = "音乐来源和星云设置", onClick = onChooseSource)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isDirectLoading -> Color(0xFFFBBF24)
                            activeIsPlaying -> Color(0xFF34D399)
                            else -> Color.White.copy(alpha = 0.40f)
                        }
                    )
            )
            Text(
                text = sourceText,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Preserve all three original shortcuts.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            skyAction()
            AuraIconCircleButton(
                tooltip = when {
                    !motionCoverEnabled -> "开启动态封面 · 哔哩哔哩 / Apple"
                    isLoadingCanvas -> "正在匹配动态封面"
                    hasCanvasStream -> "换封面 · 动态封面设置"
                    else -> "动态封面 · 匹配与设置"
                },
                icon = AuraIconKind.Motion,
                selected = motionCoverEnabled,
                onClick = onToggleMotionCover
            )
            AuraIconCircleButton(
                tooltip = if (isRoomLightfieldOn) "关闭全房光影" else "沉浸全房光影",
                icon = AuraIconKind.MoonDim,
                selected = isRoomLightfieldOn,
                onClick = onToggleRoomLightfield
            )
            AuraIconCircleButton(
                tooltip = "空间伴侣",
                icon = AuraIconKind.Companion,
                selected = false,
                onClick = onEnterCompanionMode
            )
        }
    }
}

@Composable
internal fun NowPlayingTrackMetaAndSeek(
    isDirect: Boolean,
    isIdleNowPlaying: Boolean,
    isLoadingQuickStart: Boolean,
    idleLeadTitle: String?,
    idleLeadArtist: String?,
    activeTitle: String,
    activeArtist: String,
    activeAlbum: String,
    directError: String?,
    isTrackLiked: Boolean,
    canToggleLike: Boolean,
    onToggleLike: () -> Unit,
    activeDurationMs: Long,
    positionProvider: () -> Long,
    isDraggingSeek: Boolean,
    dragSeekFraction: Float,
    onSeekDrag: (Float) -> Unit,
    onSeekFinish: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isIdleNowPlaying && !idleLeadTitle.isNullOrBlank() -> idleLeadTitle
                        isIdleNowPlaying && isLoadingQuickStart -> "正在准备曲库..."
                        activeTitle.isBlank() -> androidx.compose.ui.res.stringResource(com.taka.auravinyl.R.string.app_name)
                        else -> activeTitle
                    },
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val sub = when {
                    isDirect && !directError.isNullOrBlank() -> directError
                    isIdleNowPlaying && !idleLeadArtist.isNullOrBlank() -> idleLeadArtist
                    isIdleNowPlaying && isLoadingQuickStart -> "请稍候"
                    else -> {
                        val artistTokens = activeArtist.split(",", "、", "&", "feat.", "ft.")
                            .map { it.trim() }
                            .filter { it.length >= 3 }
                        val albumRedundant = activeAlbum.isBlank() ||
                            activeArtist.contains(activeAlbum, ignoreCase = true) ||
                            activeTitle.equals(activeAlbum, ignoreCase = true) ||
                            artistTokens.any { tok -> activeAlbum.contains(tok, ignoreCase = true) }
                        if (!albumRedundant && activeArtist.isNotBlank()) {
                            "$activeArtist  ·  $activeAlbum"
                        } else {
                            activeArtist.ifBlank { activeAlbum }
                        }
                    }
                }
                Text(
                    text = sub.ifBlank { "选择想听的歌曲" },
                    color = if (isDirect && !directError.isNullOrBlank()) Color(0xFFFCA5A5) else Color.White.copy(alpha = 0.78f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isDirect && !isIdleNowPlaying) {
                Spacer(Modifier.width(12.dp))
                val heartScale by animateFloatAsState(
                    targetValue = if (isTrackLiked) 1.10f else 1.0f,
                    animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium),
                    label = "heartPop"
                )
                GlassCircleButton(
                    size = 44.dp,
                    enabled = canToggleLike,
                    containerColor = if (isTrackLiked) Color(0xFFFF375F).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
                    onClick = onToggleLike,
                    modifier = Modifier.graphicsLayer {
                        scaleX = heartScale
                        scaleY = heartScale
                    }
                ) {
                    AuraIcon(
                        if (isTrackLiked) AuraIconKind.HeartFilled else AuraIconKind.HeartOutline,
                        tint = if (isTrackLiked) Color(0xFFFF375F) else Color.White.copy(alpha = 0.88f),
                        size = 20.dp
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        val livePositionMs = positionProvider()
        val liveFrac = if (activeDurationMs > 0L) {
            (livePositionMs.toFloat() / activeDurationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val displayFrac = if (isDraggingSeek) dragSeekFraction else liveFrac
        val displayMs = if (isDraggingSeek) (dragSeekFraction * activeDurationMs).toLong() else livePositionMs

        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(
                    visible = isDraggingSeek,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .background(Color.White.copy(alpha = 0.92f))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = formatDurationMs(displayMs),
                            color = Color(0xFF0A0D16),
                            fontSize = 13.sp
                        )
                    }
                }

                Slider(
                    value = displayFrac,
                    onValueChange = onSeekDrag,
                    onValueChangeFinished = onSeekFinish,
                    sliderSpec = SliderDefaults.sliderSpec(
                        thumbAreaSize = 36.dp,
                        thumbSize = 14.dp,
                        thumbPressedSize = 22.dp,
                        thumbHoverSize = 19.dp,
                        trackHeight = 6.dp
                    ),
                    colors = SliderDefaults.sliderColors(
                        progressColor = Color.White.copy(alpha = 0.96f),
                        trackColor = Color.White.copy(alpha = 0.20f),
                        thumbColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = formatDurationMs(displayMs), color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp)
            Text(text = formatDurationMs(activeDurationMs), color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp)
        }
    }
}

@Composable
internal fun NowPlayingTransportControls(
    isIdleNowPlaying: Boolean,
    isLoadingPlay: Boolean,
    activeIsPlaying: Boolean,
    onPrev: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.offset(z = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassCircleButton(size = 48.dp, enabled = !isIdleNowPlaying, onClick = onPrev) {
            AuraIcon(AuraIconKind.Previous, tint = Color.White, size = 21.dp)
        }
        GlassCircleButton(
            size = 64.dp,
            enabled = !isLoadingPlay,
            containerColor = Color.White.copy(alpha = if (isLoadingPlay) 0.55f else 0.96f),
            onClick = onTogglePlay
        ) {
            if (isLoadingPlay) {
                Text("···", color = Color(0xFF0A0D16), fontSize = 20.sp)
            } else {
                AuraIcon(
                    if (activeIsPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                    tint = Color(0xFF0A0D16),
                    size = 26.dp
                )
            }
        }
        GlassCircleButton(size = 48.dp, enabled = !isIdleNowPlaying, onClick = onNext) {
            AuraIcon(AuraIconKind.Next, tint = Color.White, size = 21.dp)
        }
    }
}

@Composable
internal fun NowPlayingRightHeader(
    isDirect: Boolean,
    isIdleWithQuickStart: Boolean,
    rightPanel: Int,
    queueCount: Int,
    showTranslateToggle: Boolean,
    bilingualEnabled: Boolean,
    soundstageMode: SpatialSoundstageMode,
    ambientState: AmbientSoundscapeState,
    isFloatingLyricsOpen: Boolean,
    accentColor: Color,
    onSelectRightPanel: (Int) -> Unit,
    onToggleBilingual: () -> Unit,
    onOpenSoundSanctuary: () -> Unit,
    onToggleFloatingLyrics: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedGlassChip(
                label = if (isIdleWithQuickStart) "推荐" else "歌词",
                icon = if (isIdleWithQuickStart) AuraIconKind.Sparkles else AuraIconKind.Lyrics,
                selected = rightPanel == 0,
                onClick = { onSelectRightPanel(0) }
            )
            SegmentedGlassChip(
                label = if (queueCount > 0) "队列 $queueCount" else "队列",
                icon = AuraIconKind.Queue,
                selected = rightPanel == 1,
                onClick = { onSelectRightPanel(1) }
            )
        }

        // visionOS 44dp borderless pure-icon circle buttons
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (rightPanel == 0 && !isIdleWithQuickStart && showTranslateToggle) {
                AuraIconCircleButton(
                    tooltip = if (bilingualEnabled) "关闭翻译" else "双语翻译",
                    glyphText = "译",
                    selected = bilingualEnabled,
                    onClick = onToggleBilingual
                )
            }

            val ambientActive = ambientState.scene != AmbientScene.OFF
            val customDspActive = isDirect && soundstageMode != SpatialSoundstageMode.SPATIAL_WIDE && soundstageMode != SpatialSoundstageMode.ORIGINAL
            val soundTooltip = when {
                ambientActive -> "氛围 · ${ambientState.scene.shortLabel}"
                isDirect -> "声场 · ${soundstageMode.title}"
                else -> "声场与氛围"
            }
            // Keep secondary icon button calm on default mode so Play remains the #1 visual anchor
            AuraIconCircleButton(
                tooltip = soundTooltip,
                icon = AuraIconKind.Soundstage,
                selected = ambientActive || customDspActive,
                accentDotColor = when {
                    ambientActive -> Color(0xFF34D399)
                    isDirect && soundstageMode != SpatialSoundstageMode.ORIGINAL -> Color.White.copy(alpha = 0.85f)
                    else -> null
                },
                onClick = onOpenSoundSanctuary
            )

            AuraIconCircleButton(
                tooltip = if (isFloatingLyricsOpen) "收起悬浮歌词" else "悬浮歌词",
                icon = AuraIconKind.DetachLyrics,
                selected = isFloatingLyricsOpen,
                onClick = onToggleFloatingLyrics
            )
        }
    }
}

@Composable
internal fun NowPlayingControlStrip(
    isDirect: Boolean,
    isIdleNowPlaying: Boolean,
    mediaState: NowPlayingState,
    accentColor: Color,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onStartRadio: () -> Unit,
    onSetVolume: (Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isDirect) {
            GlassCircleButton(
                size = 36.dp,
                enabled = !isIdleNowPlaying && mediaState.shuffleAction != null,
                containerColor = if (mediaState.isShuffleActive) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.08f),
                onClick = onToggleShuffle
            ) {
                AuraIcon(
                    AuraIconKind.Shuffle,
                    tint = if (mediaState.isShuffleActive) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.85f),
                    size = 15.dp
                )
            }
            val repeatActive = mediaState.repeatMode > 0
            GlassCircleButton(
                size = 36.dp,
                enabled = !isIdleNowPlaying && mediaState.repeatAction != null,
                containerColor = if (repeatActive) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.08f),
                onClick = onToggleRepeat
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AuraIcon(
                        AuraIconKind.Repeat,
                        tint = if (repeatActive) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.85f),
                        size = 15.dp
                    )
                    if (mediaState.repeatMode == 2) {
                        Text(
                            text = "1",
                            color = Color(0xFF0A0D16),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
            GlassCircleButton(
                size = 36.dp,
                enabled = !isIdleNowPlaying && mediaState.radioAction != null,
                onClick = onStartRadio
            ) {
                AuraIcon(AuraIconKind.Radio, tint = Color.White.copy(alpha = 0.85f), size = 15.dp)
            }
            Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.14f)))
        }

        AuraIcon(AuraIconKind.Volume, tint = Color.White.copy(alpha = 0.68f), size = 16.dp)
        Slider(
            value = mediaState.volumeFraction,
            onValueChange = onSetVolume,
            sliderSpec = SliderDefaults.sliderSpec(
                thumbAreaSize = 28.dp,
                thumbSize = 12.dp,
                thumbPressedSize = 17.dp,
                thumbHoverSize = 15.dp,
                trackHeight = 5.dp
            ),
            colors = SliderDefaults.sliderColors(
                progressColor = Color.White.copy(alpha = 0.92f),
                trackColor = Color.White.copy(alpha = 0.20f),
                thumbColor = Color.White
            ),
            modifier = Modifier.weight(1f)
        )
    }
}
