package com.taka.auravinyl.content

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.layout.offset
import com.taka.auravinyl.data.LightfieldIntensity
import com.taka.auravinyl.data.LyricsPayload
import com.taka.auravinyl.data.ResolvedVideoStream
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import com.taka.auravinyl.media.AmbientPalette
import com.taka.auravinyl.media.SPECTRUM_BAR_COUNT
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure Centered Immersive Lightfield View (borderless, zero chrome by default).
 *
 * Anchors the enlarged luminous album artwork dead-center in the user's field of view,
 * backed directly by the 360° room volumetric god-rays & architectural light pillars.
 * Directly beneath sits a 48-bar high-density luminous melody filament visualizer
 * with gravity peak dots, followed by optional frameless live current lyrics.
 * Tap anywhere to reveal minimal floating playback, lyrics toggle, light intensity & exit controls.
 */
@Composable
fun ImmersiveLightfieldHeroView(
    title: String,
    artist: String,
    artwork: Bitmap?,
    palette: AmbientPalette,
    isPlaying: Boolean,
    isInteractive: Boolean,
    motionEnabled: Boolean,
    motionStream: ResolvedVideoStream?,
    lyricsPayload: LyricsPayload?,
    positionProvider: () -> Long,
    bilingualEnabled: Boolean,
    showLyrics: Boolean,
    intensity: LightfieldIntensity,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShowLyrics: () -> Unit,
    onCycleIntensity: () -> Unit,
    onExitImmersive: () -> Unit,
) {
    var showControls by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(showControls, isPlaying, interactionTick) {
        if (showControls && isPlaying) {
            delay(4600L)
            showControls = false
        }
    }

    val audioEnergy by SpatialPlaybackStateBus.audioEnergy.collectAsState()
    val liveBeat = if (audioEnergy.isLivePcm) audioEnergy.beatPulse else 0f
    val liveBass = if (audioEnergy.isLivePcm) audioEnergy.bass else 0f

    // Determine active current lyric line cleanly for optional frameless subtitle
    val posMs = positionProvider()
    val activeLyric = remember(lyricsPayload?.trackKey, lyricsPayload?.lines?.size, posMs / 250L) {
        val lines = lyricsPayload?.lines.orEmpty()
        if (lines.isEmpty()) null
        else if (lyricsPayload?.isSynced == true) {
            var idx = -1
            for (i in lines.indices) {
                if (lines[i].timeMs <= posMs + 160L) idx = i else break
            }
            if (idx >= 0) lines[idx] else null
        } else {
            lines.firstOrNull()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                interactionTick++
                showControls = !showControls
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 44.dp, end = 44.dp, top = 16.dp, bottom = 78.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // 1. Centered Enlarged Album Artwork (NO glaring light orb — crisp satin hairline frame + whisper edge shadow)
            Box(
                modifier = Modifier.size(416.dp),
                contentAlignment = Alignment.Center
            ) {
                // Stereoscopic Z-protruding 396x396dp full-bleed artwork with subtle physical bezel rim
                val coverScale = 1f + liveBeat * 0.016f + liveBass * 0.008f
                Box(
                    modifier = Modifier
                        .size(396.dp)
                        .offset(z = 34.dp)
                        .graphicsLayer {
                            scaleX = coverScale
                            scaleY = coverScale
                        }
                        .clip(RoundedCornerShape(30.dp))
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.24f),
                                    palette.primary.copy(alpha = 0.22f),
                                    Color.White.copy(alpha = 0.08f)
                                )
                            ),
                            shape = RoundedCornerShape(30.dp)
                        )
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    palette.primary.copy(alpha = 0.72f),
                                    palette.secondary.copy(alpha = 0.50f),
                                    palette.deepBase
                                )
                            )
                        )
                ) {
                    if (artwork != null) {
                        val img = remember(artwork) { artwork.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                }
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AuraIcon(AuraIconKind.MusicNote, tint = Color.White.copy(alpha = 0.78f), size = 76.dp)
                        }
                    }

                    if (motionEnabled && motionStream != null) {
                        CanvasMotionCoverOverlay(
                            stream = motionStream,
                            isPlaying = isPlaying,
                            isInteractive = isInteractive,
                            cornerRadiusDp = 32.dp,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 2. Style-1 High-Density 48-Bar Luminous Melody Filaments + Gravity Peak Dots (exact cover width!)
            HighDensityMelodySpectrum(
                palette = palette,
                isPlaying = isPlaying,
                intensity = intensity,
                modifier = Modifier
                    .width(420.dp)
                    .height(86.dp)
            )

            Spacer(Modifier.height(8.dp))

            // 3. Optional Frameless Current Lyrics (user toggleable) or quiet track signature
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                contentAlignment = Alignment.Center
            ) {
                val lyricShadow = remember {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.56f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 8f
                    )
                }
                if (showLyrics && activeLyric != null) {
                    AnimatedContent(
                        targetState = activeLyric,
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                        label = "immersiveFramelessLyric"
                    ) { line ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = line.text,
                                color = Color.White.copy(alpha = 0.96f),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(shadow = lyricShadow)
                            )
                            val tr = line.translation
                            if (bilingualEnabled && !tr.isNullOrBlank()) {
                                Text(
                                    text = tr,
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(shadow = lyricShadow)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = listOf(title, artist).filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(shadow = lyricShadow),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // 4. Tap-to-reveal minimal translucent floating dock (auto-hides cleanly to preserve pure immersion)
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(300)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .offset(z = 44.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xD80A0D18))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuraIconCircleButton(
                    tooltip = "上一首",
                    icon = AuraIconKind.Previous,
                    size = 38.dp,
                    onClick = {
                        interactionTick++
                        onPrev()
                    }
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.94f))
                        .clickable {
                            interactionTick++
                            onTogglePlay()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AuraIcon(
                        if (isPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                        tint = Color(0xFF0A0D16),
                        size = 19.dp
                    )
                }
                AuraIconCircleButton(
                    tooltip = "下一首",
                    icon = AuraIconKind.Next,
                    size = 38.dp,
                    onClick = {
                        interactionTick++
                        onNext()
                    }
                )

                // Subtle vertical hairline divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )

                // Optional lyrics toggle (user decides whether to keep frameless lyrics!)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(
                            if (showLyrics) Color.White.copy(alpha = 0.90f)
                            else Color.White.copy(alpha = 0.10f)
                        )
                        .clickable {
                            interactionTick++
                            onToggleShowLyrics()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (showLyrics) "词 · 开" else "词 · 关",
                        color = if (showLyrics) Color(0xFF0A0D16) else Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp
                    )
                }

                // 3-level room lightfield intensity pill (微光 / 标准 / 浓郁)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable {
                            interactionTick++
                            onCycleIntensity()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "光影 · ${intensity.shortLabel}",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.sp
                    )
                }

                // Exit immersive lightfield
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onExitImmersive)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "退出",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Style-1 High-Density 48-Bar Luminous Melody Filaments with smooth gravity peak dots
 * and delicate dark-glass reflection. Leaf-isolated 60fps loop so parent UI never recomposes.
 */
@Composable
fun HighDensityMelodySpectrum(
    palette: AmbientPalette,
    isPlaying: Boolean,
    intensity: LightfieldIntensity,
    modifier: Modifier = Modifier,
) {
    val barCount = SPECTRUM_BAR_COUNT
    val displayBars = remember { FloatArray(barCount) { 0.05f } }
    val peakDots = remember { FloatArray(barCount) { 0.07f } }
    val peakHold = remember { FloatArray(barCount) { 0f } }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        var lastNs = System.nanoTime()
        var elapsed = 0f
        while (isActive) {
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.005f, 0.04f)
            lastNs = nowNs
            elapsed += dt

            val audio = SpatialPlaybackStateBus.audioEnergy.value
            val nowMs = System.currentTimeMillis()
            val hasFreshFft = audio.isLivePcm && (nowMs - audio.timestampMs) < 550L && audio.bars.size >= barCount

            for (i in 0 until barCount) {
                val target = when {
                    hasFreshFft -> audio.bars[i].coerceIn(0.03f, 1f)
                    isPlaying -> {
                        val norm = i.toFloat() / (barCount - 1).toFloat()
                        val beatPhase = (elapsed * (96f / 60f)) % 1f
                        val kick = exp(-beatPhase * 5.8f)
                        val snare = exp(-(((beatPhase + 0.5f) % 1f) * 7.2f))
                        val bassPart = exp(-norm * 4.2f) * kick * 0.88f
                        val melodyPart = (0.5f + 0.5f * sin(elapsed * 3.1f - norm * 9.5f)) *
                            exp(-((norm - 0.44f) / 0.27f).pow(2)) * (0.42f + 0.45f * snare)
                        val hiPart = (0.5f + 0.5f * sin(elapsed * 6.2f + i * 0.9f)) *
                            norm.pow(1.4f) * (0.20f + 0.38f * snare)
                        (0.06f + bassPart + melodyPart + hiPart).coerceIn(0.04f, 0.96f)
                    }
                    else -> {
                        (0.04f + 0.025f * sin(elapsed * 1.1f + i * 0.25f)).coerceIn(0.02f, 0.10f)
                    }
                }

                // Zero-lag instant attack (0.94) so every kick & note snaps on the exact beat, silky gravity decay
                val prev = displayBars[i]
                val next = prev + (target - prev) * (if (target > prev) 0.94f else 0.28f)
                displayBars[i] = next

                // Independent gravity peak dot per filament
                if (next >= peakDots[i]) {
                    peakDots[i] = next
                    peakHold[i] = 0.14f
                } else if (peakHold[i] > 0f) {
                    peakHold[i] -= dt
                } else {
                    peakDots[i] = max(next, peakDots[i] - dt * 0.95f)
                }
            }

            frameTick++
            delay(16L) // ~60fps silky melody wave
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick

        val w = size.width
        val h = size.height
        val baselineY = h * 0.78f
        val maxBarH = baselineY - 8f
        val reflMaxH = (h - baselineY - 2f).coerceAtLeast(4f)

        val slotW = w / barCount.toFloat()
        val barW = (slotW * 0.44f).coerceIn(2.2f, 4.5f)
        val corner = CornerRadius(barW * 0.5f, barW * 0.5f)
        val alphaMul = (0.78f + 0.22f * intensity.multiplier).coerceIn(0.65f, 1.15f)

        // Subtle luminous horizontal hairline baseline
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.20f),
                    palette.accent.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.20f),
                    Color.Transparent
                )
            ),
            start = Offset(0f, baselineY),
            end = Offset(w, baselineY),
            strokeWidth = 1f
        )

        for (i in 0 until barCount) {
            val v = displayBars[i].coerceIn(0.02f, 1f)
            val pk = peakDots[i].coerceIn(v, 1f)
            val barH = max(3f, v * maxBarH)
            val cx = (i + 0.5f) * slotW
            val left = cx - barW * 0.5f
            val top = baselineY - barH

            // Smooth horizontal spectrum color shift across the 48 filaments: primary -> secondary -> tertiary -> accent
            val frac = i.toFloat() / (barCount - 1).toFloat()
            val tint = when {
                frac < 0.36f -> lerpColor(palette.primary, palette.secondary, frac / 0.36f)
                frac < 0.72f -> lerpColor(palette.secondary, palette.accent, (frac - 0.36f) / 0.36f)
                else -> lerpColor(palette.accent, palette.tertiary, (frac - 0.72f) / 0.28f)
            }

            // Soft outer glow sheath behind each active filament
            if (v > 0.10f) {
                drawRoundRect(
                    color = tint.copy(alpha = (v * 0.28f * alphaMul).coerceIn(0f, 0.38f)),
                    topLeft = Offset(cx - barW * 1.45f, top - 2f),
                    size = Size(barW * 2.9f, barH + 4f),
                    cornerRadius = CornerRadius(barW * 1.4f, barW * 1.4f)
                )
            }

            // Main high-density luminous glass filament
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.72f + v * 0.26f).coerceIn(0f, 0.98f)),
                        tint.copy(alpha = (0.68f + v * 0.30f).coerceIn(0f, 0.96f)),
                        palette.primary.copy(alpha = 0.52f)
                    ),
                    startY = top,
                    endY = baselineY
                ),
                topLeft = Offset(left, top),
                size = Size(barW, barH),
                cornerRadius = corner
            )

            // Crisp slow-falling gravity peak spark floating just above each filament
            val peakY = (baselineY - pk * maxBarH - 4.5f).coerceAtLeast(2.5f)
            if (pk > 0.08f) {
                drawCircle(
                    color = Color.White.copy(alpha = (0.55f + pk * 0.45f).coerceIn(0f, 0.98f)),
                    radius = barW * 0.58f,
                    center = Offset(cx, peakY)
                )
            }

            // Delicate dark-glass reflection beneath the baseline
            val reflH = (barH * 0.28f).coerceAtMost(reflMaxH)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        tint.copy(alpha = (0.24f * v * alphaMul).coerceIn(0f, 0.28f)),
                        Color.Transparent
                    ),
                    startY = baselineY + 1.5f,
                    endY = baselineY + 1.5f + reflH
                ),
                topLeft = Offset(left, baselineY + 1.5f),
                size = Size(barW, reflH),
                cornerRadius = corner
            )
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val c = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * c,
        green = a.green + (b.green - a.green) * c,
        blue = a.blue + (b.blue - a.blue) * c,
        alpha = a.alpha + (b.alpha - a.alpha) * c
    )
}
