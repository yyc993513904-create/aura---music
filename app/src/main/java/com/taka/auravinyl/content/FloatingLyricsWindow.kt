package com.taka.auravinyl.content

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pico.spatial.ui.design.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import com.taka.auravinyl.platform.DebugBridge
import kotlinx.coroutines.delay

/**
 * Shared Space Detached Floating Spatial Lyrics Bar (760 x 186 dp).
 *
 * Users can detach this translucent visionOS-style teleprompter bar from Aura Music
 * and drag it anywhere in their room — e.g. hovering above a Mac monitor while the
 * main player shrinks into a 340x340 silent Mini Cover on the side.
 */
@Composable
fun WindowContainerScope.FloatingLyricsWindow() {
    val snapshot by SpatialPlaybackStateBus.snapshot.collectAsState()
    val navigator = LocalSpatialNavigator.current
    val view = LocalView.current

    var showControls by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        SpatialPlaybackStateBus.setFloatingLyricsOpen(true)
        DebugBridge.attachLyricsView(view)
        onDispose {
            SpatialPlaybackStateBus.setFloatingLyricsOpen(false)
        }
    }

    LaunchedEffect(view) {
        DebugBridge.attachLyricsView(view)
    }

    LaunchedEffect(showControls, snapshot.isPlaying, interactionTick) {
        if (showControls && snapshot.isPlaying) {
            delay(5000L)
            showControls = false
        }
    }

    val cPrimary by animateColorAsState(snapshot.palette.primary, tween(900, easing = FastOutSlowInEasing), label = "flP")
    val cAccent by animateColorAsState(snapshot.palette.accent, tween(900, easing = FastOutSlowInEasing), label = "flA")
    val cDeep by animateColorAsState(snapshot.palette.deepBase, tween(900, easing = FastOutSlowInEasing), label = "flD")

    val lines = snapshot.lyricsPayload?.lines.orEmpty()
    val isSynced = snapshot.lyricsPayload?.isSynced == true
    val activeIndex = remember(lines, snapshot.livePositionMs, isSynced) {
        if (!isSynced) -1
        else {
            var idx = -1
            for (i in lines.indices) {
                if (lines[i].timeMs <= snapshot.livePositionMs + 280L) idx = i else break
            }
            idx
        }
    }

    val currentLine = if (activeIndex in lines.indices) lines[activeIndex] else null
    val nextLine = when {
        activeIndex >= 0 && activeIndex + 1 in lines.indices -> lines[activeIndex + 1]
        isSynced && activeIndex == -1 && lines.isNotEmpty() -> lines[0]
        else -> null
    }
    val progressFraction = if (snapshot.durationMs > 0L) {
        (snapshot.livePositionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowConstraints(
                minWidth = 520.dp,
                minHeight = 148.dp,
                maxWidth = 1040.dp,
                maxHeight = 260.dp,
            )
            .clip(RoundedCornerShape(32.dp))
            .background(Color(0xB00C1324))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        cDeep.copy(alpha = 0.40f),
                        Color.Black.copy(alpha = 0.34f),
                        cPrimary.copy(alpha = 0.18f),
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.26f),
                        cAccent.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.08f),
                    )
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                interactionTick++
                showControls = !showControls
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Left: Floating Z-depth mini album art + live track badge
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .offset(z = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(cPrimary.copy(alpha = 0.28f))
                    .auraHover()
                    .clickable {
                        interactionTick++
                        SpatialPlaybackStateBus.onTogglePlay?.invoke()
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = snapshot.artwork
                if (bmp != null) {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = snapshot.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AuraIcon(AuraIconKind.MusicNote, tint = Color.White.copy(alpha = 0.85f), size = 30.dp)
                }
                if (!snapshot.isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.Play, tint = Color.White, size = 24.dp)
                    }
                }
            }

            // Center: True Z-protruding active lyric line + Chinese translation + faint next line
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveAudioWaveBars(
                        isPlaying = snapshot.isPlaying,
                        color = cAccent,
                        barCount = 4,
                        height = 12.dp,
                        barWidth = 2.6.dp
                    )
                    Text(
                        text = listOf(snapshot.title, snapshot.artist)
                            .filter { it.isNotBlank() && it != "等待播放曲目" }
                            .joinToString("  ·  ")
                            .ifBlank { "星弦 · 空间歌词" },
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(8.dp))

                AnimatedContent(
                    targetState = Triple(
                        activeIndex,
                        currentLine?.text ?: "",
                        if (snapshot.bilingualEnabled) currentLine?.translation.orEmpty() else ""
                    ),
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 320f)) { it / 3 })
                            .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 4 })
                    },
                    label = "floatingLyricLine"
                ) { (idx, mainText, transText) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(z = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        when {
                            snapshot.isLoadingLyrics -> {
                                Text(
                                    text = "正在同步时间轴歌词...",
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            mainText.isNotBlank() -> {
                                Text(
                                    text = mainText,
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Normal,
                                    lineHeight = 34.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (transText.isNotBlank()) {
                                    Text(
                                        text = transText,
                                        color = cAccent.copy(alpha = 0.96f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (nextLine != null) {
                                    Text(
                                        text = nextLine.text,
                                        color = Color.White.copy(alpha = 0.40f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            isSynced && idx == -1 -> {
                                Text(
                                    text = if (snapshot.isPlaying) "前奏聆听中 · 即将进入首句" else "轻点播放继续聆听",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (nextLine != null) {
                                    Text(
                                        text = "即将演唱：${nextLine.text}",
                                        color = Color.White.copy(alpha = 0.48f),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = if (snapshot.lyricsPayload?.isInstrumental == true) "纯音乐 · 沉浸聆听" else snapshot.title,
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = snapshot.artist,
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Right: Compact glass actions (always cleanly accessible, transport expands on tap)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.offset(z = 14.dp)
            ) {
                AnimatedVisibility(
                    visible = showControls || !snapshot.isPlaying,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(220))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassCircleButton(
                            size = 36.dp,
                            containerColor = if (snapshot.bilingualEnabled) Color.White else Color.White.copy(alpha = 0.12f),
                            onClick = {
                                interactionTick++
                                SpatialPlaybackStateBus.onToggleBilingual?.invoke()
                            }
                        ) {
                            Text(
                                "译",
                                color = if (snapshot.bilingualEnabled) Color(0xFF0A0D16) else Color.White,
                                fontSize = 13.sp
                            )
                        }

                        GlassCircleButton(size = 36.dp, onClick = {
                            interactionTick++
                            SpatialPlaybackStateBus.onPrev?.invoke()
                        }) {
                            AuraIcon(AuraIconKind.Previous, tint = Color.White, size = 15.dp)
                        }
                        GlassCircleButton(
                            size = 44.dp,
                            containerColor = Color.White.copy(alpha = 0.94f),
                            onClick = {
                                interactionTick++
                                SpatialPlaybackStateBus.onTogglePlay?.invoke()
                            }
                        ) {
                            AuraIcon(
                                if (snapshot.isPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                                tint = Color(0xFF0A0D16),
                                size = 18.dp
                            )
                        }
                        GlassCircleButton(size = 36.dp, onClick = {
                            interactionTick++
                            SpatialPlaybackStateBus.onNext?.invoke()
                        }) {
                            AuraIcon(AuraIconKind.Next, tint = Color.White, size = 15.dp)
                        }
                    }
                }

                // Close detached floating lyrics window cleanly
                GlassCircleButton(
                    size = 36.dp,
                    containerColor = Color.White.copy(alpha = 0.12f),
                    onClick = {
                        SpatialPlaybackStateBus.setFloatingLyricsOpen(false)
                        runCatching { navigator.closeWindowContainer() }
                    }
                ) {
                    AuraIcon(AuraIconKind.Close, tint = Color.White.copy(alpha = 0.88f), size = 14.dp)
                }
            }
        }

        // Isolated leaf composable for 30Hz PCM audio filament -> zero root-window recomposition!
        if (snapshot.isPlaying) {
            FloatingLyricsAudioFilament(
                accentColor = cAccent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 11.dp)
                    .height(10.dp)
            )
        }

        if (progressFraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 5.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0.01f, 1f))
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            Brush.horizontalGradient(listOf(cAccent.copy(alpha = 0.85f), Color.White.copy(alpha = 0.92f)))
                        )
                )
            }
        }
    }
}

@Composable
private fun FloatingLyricsAudioFilament(
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val audioEnergyState = SpatialPlaybackStateBus.audioEnergy.collectAsState()
    Canvas(modifier = modifier) {
        val audioEnergy = audioEnergyState.value
        if (!audioEnergy.isLivePcm) return@Canvas
        val barCount = 28
        val gap = 4.dp.toPx()
        val bw = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val centerIdx = (barCount - 1) / 2f
        for (i in 0 until barCount) {
            val dist = kotlin.math.abs(i - centerIdx) / centerIdx
            val bandVal = when {
                dist < 0.35f -> audioEnergy.bass * 0.78f + audioEnergy.beatPulse * 0.35f
                dist < 0.70f -> audioEnergy.mid * 0.85f + audioEnergy.energy * 0.25f
                else -> audioEnergy.treble * 0.80f + audioEnergy.energy * 0.20f
            }
            val envelope = (1f - dist * 0.55f) * (0.18f + bandVal.coerceIn(0f, 1f) * 0.82f)
            val h = (size.height * envelope).coerceIn(2f, size.height)
            val x = i * (bw + gap)
            drawRoundRect(
                color = if (dist < 0.45f) accentColor.copy(alpha = 0.50f + 0.42f * envelope) else Color.White.copy(alpha = 0.32f + 0.40f * envelope),
                topLeft = Offset(x, size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2f, bw / 2f)
            )
        }
    }
}
