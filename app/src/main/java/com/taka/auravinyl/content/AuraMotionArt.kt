package com.taka.auravinyl.content

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spring as spatialHoverSpring
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.graphics.SpatialHoverStyle
import com.taka.auravinyl.data.ResolvedVideoStream
import com.taka.auravinyl.media.AmbientPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native PICO OS 6 eye-tracking & hand-ray hover shimmer highlight.
 */
fun Modifier.auraHover(): Modifier = this.spatialHoverEffect(SpatialHoverStyle.Highlight)

/**
 * Tactile spatial card hover: combines PICO OS 6 native eye/hand shimmer highlight
 * with spring-driven pop-out scaling when gazed at or pointed to in space.
 */
fun Modifier.auraSpatialCardHover(popScale: Float = 1.038f): Modifier =
    this
        .spatialHoverEffect(SpatialHoverStyle.Highlight)
        .spatialHoverEffect { ctx ->
            animation(spatialHoverSpring(0.72f, 360f)) {
                scale(if (ctx.isActive) popScale else 1f)
            }
        }

/**
 * Apple Music / visionOS Liquid Jewel Mesh Aurora backdrop.
 */
@Composable
fun LiquidMeshAuroraBackdrop(
    palette: AmbientPalette,
    isPlaying: Boolean,
    dimForVideo: Boolean = false,
    theaterDark: Boolean = false,
    isInteractive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val cPrimary by animateColorAsState(palette.primary, tween(1200, easing = FastOutSlowInEasing), label = "cP")
    val cSecondary by animateColorAsState(palette.secondary, tween(1200, easing = FastOutSlowInEasing), label = "cS")
    val cTertiary by animateColorAsState(palette.tertiary, tween(1200, easing = FastOutSlowInEasing), label = "cT")
    val cAccent by animateColorAsState(palette.accent, tween(1200, easing = FastOutSlowInEasing), label = "cA")
    val cDeep by animateColorAsState(palette.deepBase, tween(1200, easing = FastOutSlowInEasing), label = "cD")

    var phase by remember { mutableFloatStateOf(0f) }
    var speedFactor by remember { mutableFloatStateOf(if (isPlaying) 1f else 0.14f) }

    LaunchedEffect(isPlaying, dimForVideo, isInteractive) {
        if (!isInteractive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val targetSpeed = when {
                        dimForVideo -> 0.06f
                        isPlaying -> 1.0f
                        else -> 0.14f
                    }
                    speedFactor += (targetSpeed - speedFactor) * (dt * 2.4f).coerceAtMost(1f)
                    phase = (phase + dt * 0.45f * speedFactor) % (2f * PI.toFloat() * 100f)
                }
                lastNs = now
            }
        }
    }

    val moteAlpha by animateFloatAsState(
        targetValue = if (isPlaying && !dimForVideo) 1f else 0f,
        animationSpec = tween(900),
        label = "motes"
    )
    val videoScrim by animateFloatAsState(
        targetValue = when {
            theaterDark -> 0.90f
            dimForVideo -> 0.72f
            else -> 0.28f
        },
        animationSpec = tween(550),
        label = "videoScrim"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    cDeep.copy(alpha = 0.88f),
                    Color(0xFF070A14).copy(alpha = 0.84f),
                    cDeep.copy(alpha = 0.86f)
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        val alphaScale = when {
            theaterDark -> 0.14f
            dimForVideo -> 0.36f
            else -> 1f
        }

        val x1 = w * (0.22f + 0.12f * sin(phase * 0.73f))
        val y1 = h * (0.36f + 0.15f * cos(phase * 0.51f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cPrimary.copy(alpha = 0.76f * alphaScale), cPrimary.copy(alpha = 0.30f * alphaScale), Color.Transparent),
                center = Offset(x1, y1),
                radius = w * 0.54f
            ),
            radius = w * 0.54f,
            center = Offset(x1, y1)
        )

        val x2 = w * (0.78f + 0.13f * cos(phase * 0.59f))
        val y2 = h * (0.68f + 0.14f * sin(phase * 0.43f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cSecondary.copy(alpha = 0.66f * alphaScale), cSecondary.copy(alpha = 0.22f * alphaScale), Color.Transparent),
                center = Offset(x2, y2),
                radius = w * 0.52f
            ),
            radius = w * 0.52f,
            center = Offset(x2, y2)
        )

        val x3 = w * (0.68f + 0.16f * sin(phase * 0.41f + 1.9f))
        val y3 = h * (0.20f + 0.14f * cos(phase * 0.67f + 0.8f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cTertiary.copy(alpha = 0.54f * alphaScale), cTertiary.copy(alpha = 0.14f * alphaScale), Color.Transparent),
                center = Offset(x3, y3),
                radius = w * 0.44f
            ),
            radius = w * 0.44f,
            center = Offset(x3, y3)
        )

        val x4 = w * (0.30f + 0.10f * cos(phase * 0.87f + 2.5f))
        val y4 = h * (0.74f + 0.11f * sin(phase * 0.77f + 1.2f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cAccent.copy(alpha = 0.36f * alphaScale), Color.Transparent),
                center = Offset(x4, y4),
                radius = w * 0.36f
            ),
            radius = w * 0.36f,
            center = Offset(x4, y4)
        )

        if (moteAlpha > 0.02f) {
            for (i in 0 until 14) {
                val seed = i * 1.73f
                val mx = w * (0.08f + 0.84f * ((0.5f + 0.5f * sin(phase * (0.18f + (i % 4) * 0.05f) + seed))))
                val my = h * (0.10f + 0.80f * ((0.5f + 0.5f * cos(phase * (0.15f + (i % 3) * 0.06f) + seed * 1.4f))))
                val pulse = 0.35f + 0.65f * (0.5f + 0.5f * sin(phase * 1.1f + seed * 2.1f))
                val r = (1.8f + (i % 3) * 1.1f) * density
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f * pulse * moteAlpha),
                    radius = r,
                    center = Offset(mx, my)
                )
            }
        }

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (theaterDark) 0.02f else 0.08f),
                    Color.Transparent,
                    Color.Black.copy(alpha = videoScrim)
                )
            )
        )
    }
}

/**
 * Apple Music / Spotify Canvas hybrid 3D floating album artwork stage.
 * Supports both ultra-sharp static artwork AND muted looping 1:1 cinema Motion Canvas video!
 */
@Composable
fun SpatialAlbumStage(
    trackKey: String,
    artwork: Bitmap?,
    palette: AmbientPalette,
    isPlaying: Boolean,
    isInteractive: Boolean = true,
    motionEnabled: Boolean = false,
    motionStream: ResolvedVideoStream? = null,
    size: Dp = 304.dp,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val livingArtActive = motionEnabled && motionStream == null
    val scale by animateFloatAsState(
        targetValue = when {
            isPlaying && livingArtActive -> 1.02f
            isPlaying -> 1.0f
            else -> 0.89f
        },
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 210f),
        label = "coverScale"
    )
    val floatDepth by animateDpAsState(
        targetValue = if (isPlaying) (if (livingArtActive) 44.dp else 38.dp) else 10.dp,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 175f),
        label = "coverZ"
    )

    // Frame-clock driven micro-motion: halts completely when paused or headset sleeps (0 idle wakeups!)
    var animTimeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isInteractive, livingArtActive) {
        if ((!isPlaying && !livingArtActive) || !isInteractive) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = ((now - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val speed = if (isPlaying) 1.0f else 0.45f
                    animTimeSec = (animTimeSec + dt * speed) % 3600f
                }
                lastNs = now
            }
        }
    }

    val motionAmp = if (livingArtActive) 1.9f else 1.0f
    val breath = if (isPlaying || livingArtActive) 0.5f + 0.5f * sin(animTimeSec * (PI.toFloat() / 4.2f)) else 0f
    val tiltPhase = animTimeSec * ((2.0 * PI).toFloat() / if (livingArtActive) 8.5f else 12f)
    val glintCycle = (animTimeSec % if (livingArtActive) 5.5f else 9f) / if (livingArtActive) 5.5f else 9f
    val glintPos = -0.8f + glintCycle * 3.4f

    val rotY = if (isPlaying || livingArtActive) sin(tiltPhase) * 2.6f * motionAmp else 0f
    val rotX = if (isPlaying || livingArtActive) cos(tiltPhase * 0.8f) * 1.6f * motionAmp else 0f

    val cPrimary by animateColorAsState(palette.primary, tween(950), label = "haloP")
    val cTertiary by animateColorAsState(palette.tertiary, tween(950), label = "haloT")
    val cAccent by animateColorAsState(palette.accent, tween(950), label = "haloA")

    val stageSize = size + 62.dp

    Box(
        modifier = modifier.size(stageSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val haloAlpha = if (isPlaying) 0.56f + breath * 0.18f else 0.24f
            val rMain = this.size.minDimension * (0.48f + if (isPlaying) breath * 0.045f else 0f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cPrimary.copy(alpha = haloAlpha),
                        cTertiary.copy(alpha = haloAlpha * 0.48f),
                        Color.Transparent
                    ),
                    center = Offset(center.x, center.y + 18f),
                    radius = rMain
                ),
                radius = rMain,
                center = Offset(center.x, center.y + 18f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (isPlaying) 0.58f else 0.34f),
                        Color.Transparent
                    ),
                    center = Offset(center.x, center.y + 30f),
                    radius = this.size.minDimension * 0.43f
                ),
                radius = this.size.minDimension * 0.43f,
                center = Offset(center.x, center.y + 30f)
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .offset(z = floatDepth)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationX = rotX
                    rotationY = rotY
                    cameraDistance = 18f * density
                }
                .clip(RoundedCornerShape(30.dp))
                .auraHover()
                .background(Color(0xFF121624))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePlay
                )
        ) {
            // Base static HD artwork
            AnimatedContent(
                targetState = Pair(trackKey, artwork),
                transitionSpec = {
                    (fadeIn(tween(420)) + scaleIn(initialScale = 0.94f, animationSpec = tween(420)))
                        .togetherWith(fadeOut(tween(260)) + scaleOut(targetScale = 1.03f, animationSpec = tween(260)))
                },
                label = "artworkTransition"
            ) { (_, bmp) ->
                if (bmp != null) {
                    val img = remember(bmp) { bmp.asImageBitmap() }
                    Image(
                        bitmap = img,
                        contentDescription = "Album Artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(cPrimary.copy(alpha = 0.72f), cTertiary.copy(alpha = 0.50f), Color(0xFF0E1322))
                            )
                        )
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AuraIcon(AuraIconKind.MusicNote, tint = Color.White.copy(alpha = 0.78f), size = 64.dp)
                    }
                }
            }

            // Optional Spotify-Canvas / Apple Animated Art 1:1 muted looping motion cover
            if (motionEnabled && motionStream != null) {
                CanvasMotionCoverOverlay(
                    stream = motionStream,
                    isPlaying = isPlaying,
                    isInteractive = isInteractive,
                    cornerRadiusDp = 30.dp,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Diagonal glass specular sheen + Spatial Living Art chromatic shimmer when no MV video source
            Canvas(modifier = Modifier.fillMaxSize()) {
                if ((isPlaying || livingArtActive) && glintPos in -0.5f..1.6f) {
                    val x = this.size.width * glintPos
                    val sheenAlpha = if (livingArtActive) 0.22f else 0.12f
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                            start = Offset(x - this.size.width * 0.30f, 0f),
                            end = Offset(x + this.size.width * 0.14f, this.size.height)
                        )
                    )
                }
                if (livingArtActive) {
                    val orbX = this.size.width * (0.5f + 0.32f * sin(tiltPhase * 1.3f))
                    val orbY = this.size.height * (0.38f + 0.26f * cos(tiltPhase * 0.9f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cAccent.copy(alpha = 0.20f + breath * 0.10f),
                                cPrimary.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(orbX, orbY),
                            radius = this.size.width * 0.65f
                        ),
                        radius = this.size.width * 0.65f,
                        center = Offset(orbX, orbY)
                    )
                    for (i in 0 until 8) {
                        val seed = i * 1.91f
                        val px = this.size.width * (0.12f + 0.76f * (0.5f + 0.5f * sin(animTimeSec * (0.35f + (i % 3) * 0.12f) + seed)))
                        val py = this.size.height * (0.12f + 0.76f * (0.5f + 0.5f * cos(animTimeSec * (0.28f + (i % 4) * 0.10f) + seed * 1.3f)))
                        val sparkle = 0.25f + 0.75f * (0.5f + 0.5f * sin(animTimeSec * 1.8f + seed * 2.1f))
                        drawCircle(
                            color = Color.White.copy(alpha = 0.26f * sparkle),
                            radius = (1.6f + (i % 3) * 0.9f) * density,
                            center = Offset(px, py)
                        )
                    }
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Transparent)
                    )
                )
            }

            // Precision frosted glass inner rim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.46f),
                                cAccent.copy(alpha = 0.22f),
                                Color.White.copy(alpha = 0.12f)
                            )
                        ),
                        shape = RoundedCornerShape(30.dp)
                    )
            )
        }
    }
}

/**
 * Muted, center-cropped, hardware-decoded 1:1 looping video canvas inside the 3D album art frame.
 */
@Composable
internal fun CanvasMotionCoverOverlay(
    stream: ResolvedVideoStream,
    isPlaying: Boolean,
    isInteractive: Boolean = true,
    cornerRadiusDp: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    var mpRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var surfRef by remember { mutableStateOf<Surface?>(null) }
    var tvRef by remember { mutableStateOf<TextureView?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var firstFrameRendered by remember { mutableStateOf(false) }
    var vw by remember { mutableIntStateOf(16) }
    var vh by remember { mutableIntStateOf(9) }

    val shouldPlayVideo = isPlaying && isInteractive
    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered && isPlaying) 1f else 0f,
        animationSpec = tween(550),
        label = "canvasFade"
    )

    fun applyCenterCrop(tv: TextureView?, videoW: Int, videoH: Int) {
        if (tv == null || tv.width <= 0 || tv.height <= 0 || videoW <= 0 || videoH <= 0) return
        val viewRatio = tv.width.toFloat() / tv.height.toFloat()
        val videoRatio = videoW.toFloat() / videoH.toFloat()
        val sx: Float
        val sy: Float
        if (videoRatio > viewRatio) {
            sx = videoRatio / viewRatio
            sy = 1f
        } else {
            sx = 1f
            sy = viewRatio / videoRatio
        }
        val m = Matrix()
        m.setScale(sx, sy, tv.width / 2f, tv.height / 2f)
        tv.setTransform(m)
    }

    LaunchedEffect(stream, surfRef) {
        mpRef?.let { old ->
            runCatching { old.stop() }
            runCatching { old.release() }
        }
        mpRef = null
        isPrepared = false
        firstFrameRendered = false
        val surf = surfRef ?: return@LaunchedEffect
        val tv = tvRef ?: return@LaunchedEffect

        val mp = MediaPlayer()
        mpRef = mp
        runCatching {
            mp.setSurface(surf)
            mp.setVolume(0f, 0f)
            mp.isLooping = true
            mp.setDataSource(tv.context, Uri.parse(stream.url), stream.headers)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                if (w > 0 && h > 0) {
                    vw = w
                    vh = h
                    tv.post { applyCenterCrop(tv, w, h) }
                }
            }
            mp.setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    firstFrameRendered = true
                }
                false
            }
            mp.setOnSeekCompleteListener {
                if (isPrepared && shouldPlayVideo) firstFrameRendered = true
            }
            mp.setOnPreparedListener { ready ->
                isPrepared = true
                // Skip dark intro frames right into visual action (12s into MV if longer than 30s)
                if (ready.duration > 30_000) {
                    runCatching { ready.seekTo(12_000) }
                } else if (shouldPlayVideo) {
                    firstFrameRendered = true
                }
                if (shouldPlayVideo) ready.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                isPrepared = false
                firstFrameRendered = false
                true
            }
            mp.prepareAsync()
        }
    }

    LaunchedEffect(shouldPlayVideo, isPrepared) {
        val mp = mpRef ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (shouldPlayVideo) {
            runCatching { if (!mp.isPlaying) mp.start() }
        } else {
            runCatching { if (mp.isPlaying) mp.pause() }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mpRef?.stop() }
            runCatching { mpRef?.release() }
            mpRef = null
            runCatching { surfRef?.release() }
            surfRef = null
        }
    }

    Box(modifier = modifier.graphicsLayer { alpha = videoAlpha }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    val cornerPx = cornerRadiusDp.value * ctx.resources.displayMetrics.density
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, cornerPx)
                        }
                    }
                    clipToOutline = true
                    tvRef = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            surfRef = Surface(st)
                            applyCenterCrop(this@apply, vw, vh)
                        }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                            applyCenterCrop(this@apply, vw, vh)
                        }
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching { mpRef?.setSurface(null) }
                            runCatching { surfRef?.release() }
                            surfRef = null
                            return true
                        }
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            }
        )
    }
}

/**
 * Tactile spring-animated glass circular button with native PICO OS 6 eye-tracking hover shimmer.
 */
@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    size: Dp = 46.dp,
    containerColor: Color = Color.White.copy(alpha = 0.11f),
    borderColor: Color = Color.White.copy(alpha = 0.20f),
    elevationZ: Dp = 0.dp,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "btnScale"
    )
    Box(
        modifier = modifier
            .size(size)
            .offset(z = elevationZ)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.36f
            }
            .clip(CircleShape)
            .then(if (enabled) Modifier.auraHover() else Modifier)
            .background(containerColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun LiveAudioWaveBars(
    isPlaying: Boolean,
    color: Color,
    barCount: Int = 4,
    height: Dp = 16.dp,
    barWidth: Dp = 3.dp,
    modifier: Modifier = Modifier,
) {
    val t = if (isPlaying) {
        val inf = rememberInfiniteTransition(label = "eq")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "eqT"
        ).value
    } else 0f
    val totalWidth = barWidth * barCount + 2.5.dp * (barCount - 1)
    Canvas(modifier = modifier.size(width = totalWidth, height = height)) {
        val bw = barWidth.toPx()
        val gap = 2.5.dp.toPx()
        for (i in 0 until barCount) {
            val frac = if (isPlaying) {
                val wave = 0.5f + 0.5f * sin(t * (1f + (i % 3) * 0.45f) + i * 1.35f)
                0.22f + wave * 0.78f
            } else {
                0.22f
            }
            val h = this.size.height * frac
            val x = i * (bw + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, this.size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2f, bw / 2f)
            )
        }
    }
}

enum class AuraIconKind {
    Play,
    Pause,
    Previous,
    Next,
    HeartOutline,
    HeartFilled,
    Shuffle,
    Repeat,
    Radio,
    Lyrics,
    Queue,
    Search,
    Video,
    MusicNote,
    Library,
    Volume,
    Back,
    Sparkles,
    Close,
    Forward10,
    Replay10,
    Fullscreen,
    ExitFullscreen,
    Motion,
    Plus,
    Refresh,
    User,
    MiniWindow,
    ExpandWindow,
    DetachLyrics,
    MoonDim,
    KeySettings,
}

@Composable
fun AuraIcon(
    kind: AuraIconKind,
    tint: Color = Color.White,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.088f).coerceAtLeast(1.8f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            AuraIconKind.Play -> {
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.28f, h * 0.84f)
                    close()
                }
                drawPath(p, color = tint)
            }

            AuraIconKind.Pause -> {
                val bw = w * 0.22f
                val bh = h * 0.66f
                val r = CornerRadius(bw * 0.42f, bw * 0.42f)
                drawRoundRect(tint, Offset(w * 0.22f, h * 0.17f), Size(bw, bh), r)
                drawRoundRect(tint, Offset(w * 0.56f, h * 0.17f), Size(bw, bh), r)
            }

            AuraIconKind.Previous -> {
                val barW = w * 0.11f
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.20f), Size(barW, h * 0.60f), CornerRadius(barW / 2f))
                val p = Path().apply {
                    moveTo(w * 0.80f, h * 0.20f)
                    lineTo(w * 0.34f, h * 0.50f)
                    lineTo(w * 0.80f, h * 0.80f)
                    close()
                }
                drawPath(p, color = tint)
            }

            AuraIconKind.Next -> {
                val barW = w * 0.11f
                drawRoundRect(tint, Offset(w * 0.73f, h * 0.20f), Size(barW, h * 0.60f), CornerRadius(barW / 2f))
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.20f)
                    lineTo(w * 0.66f, h * 0.50f)
                    lineTo(w * 0.20f, h * 0.80f)
                    close()
                }
                drawPath(p, color = tint)
            }

            AuraIconKind.HeartOutline, AuraIconKind.HeartFilled -> {
                val p = Path().apply {
                    moveTo(w * 0.50f, h * 0.84f)
                    cubicTo(w * 0.14f, h * 0.60f, w * 0.10f, h * 0.34f, w * 0.24f, h * 0.22f)
                    cubicTo(w * 0.34f, h * 0.14f, w * 0.46f, h * 0.20f, w * 0.50f, h * 0.30f)
                    cubicTo(w * 0.54f, h * 0.20f, w * 0.66f, h * 0.14f, w * 0.76f, h * 0.22f)
                    cubicTo(w * 0.90f, h * 0.34f, w * 0.86f, h * 0.60f, w * 0.50f, h * 0.84f)
                    close()
                }
                if (kind == AuraIconKind.HeartFilled) drawPath(p, color = tint)
                else drawPath(p, color = tint, style = stroke)
            }

            AuraIconKind.Shuffle -> {
                val p1 = Path().apply {
                    moveTo(w * 0.14f, h * 0.30f); lineTo(w * 0.34f, h * 0.30f)
                    lineTo(w * 0.66f, h * 0.70f); lineTo(w * 0.84f, h * 0.70f)
                }
                val p2 = Path().apply {
                    moveTo(w * 0.14f, h * 0.70f); lineTo(w * 0.34f, h * 0.70f)
                    lineTo(w * 0.66f, h * 0.30f); lineTo(w * 0.84f, h * 0.30f)
                }
                drawPath(p1, tint, style = stroke)
                drawPath(p2, tint, style = stroke)
                drawLine(tint, Offset(w * 0.74f, h * 0.20f), Offset(w * 0.86f, h * 0.30f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.74f, h * 0.40f), Offset(w * 0.86f, h * 0.30f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.74f, h * 0.60f), Offset(w * 0.86f, h * 0.70f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.74f, h * 0.80f), Offset(w * 0.86f, h * 0.70f), sw, StrokeCap.Round)
            }

            AuraIconKind.Repeat -> {
                val p1 = Path().apply {
                    moveTo(w * 0.18f, h * 0.44f); lineTo(w * 0.18f, h * 0.32f)
                    quadraticTo(w * 0.18f, h * 0.24f, w * 0.28f, h * 0.24f); lineTo(w * 0.82f, h * 0.24f)
                }
                val p2 = Path().apply {
                    moveTo(w * 0.82f, h * 0.56f); lineTo(w * 0.82f, h * 0.68f)
                    quadraticTo(w * 0.82f, h * 0.76f, w * 0.72f, h * 0.76f); lineTo(w * 0.18f, h * 0.76f)
                }
                drawPath(p1, tint, style = stroke)
                drawPath(p2, tint, style = stroke)
                drawLine(tint, Offset(w * 0.72f, h * 0.14f), Offset(w * 0.84f, h * 0.24f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.72f, h * 0.34f), Offset(w * 0.84f, h * 0.24f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.28f, h * 0.66f), Offset(w * 0.16f, h * 0.76f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.28f, h * 0.86f), Offset(w * 0.16f, h * 0.76f), sw, StrokeCap.Round)
            }

            AuraIconKind.Radio -> {
                drawCircle(tint, radius = w * 0.10f, center = Offset(w * 0.50f, h * 0.52f))
                drawArc(tint, -42f, 84f, false, Offset(w * 0.26f, h * 0.28f), Size(w * 0.48f, h * 0.48f), style = stroke)
                drawArc(tint, 138f, 84f, false, Offset(w * 0.26f, h * 0.28f), Size(w * 0.48f, h * 0.48f), style = stroke)
                drawArc(tint, -46f, 92f, false, Offset(w * 0.12f, h * 0.14f), Size(w * 0.76f, h * 0.76f), style = stroke)
                drawArc(tint, 134f, 92f, false, Offset(w * 0.12f, h * 0.14f), Size(w * 0.76f, h * 0.76f), style = stroke)
            }

            AuraIconKind.Lyrics -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.54f), CornerRadius(w * 0.14f), style = stroke)
                drawLine(tint, Offset(w * 0.30f, h * 0.35f), Offset(w * 0.70f, h * 0.35f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.30f, h * 0.51f), Offset(w * 0.56f, h * 0.51f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.36f, h * 0.70f), Offset(w * 0.28f, h * 0.86f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.70f), Offset(w * 0.28f, h * 0.86f), sw, StrokeCap.Round)
            }

            AuraIconKind.Queue -> {
                drawLine(tint, Offset(w * 0.16f, h * 0.26f), Offset(w * 0.84f, h * 0.26f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.16f, h * 0.74f), Offset(w * 0.56f, h * 0.74f), sw, StrokeCap.Round)
                val p = Path().apply {
                    moveTo(w * 0.68f, h * 0.64f); lineTo(w * 0.86f, h * 0.74f); lineTo(w * 0.68f, h * 0.84f); close()
                }
                drawPath(p, tint)
            }

            AuraIconKind.Search -> {
                drawCircle(tint, radius = w * 0.28f, center = Offset(w * 0.44f, h * 0.44f), style = stroke)
                drawLine(tint, Offset(w * 0.64f, h * 0.64f), Offset(w * 0.86f, h * 0.86f), sw * 1.15f, StrokeCap.Round)
            }

            AuraIconKind.Video -> {
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.20f), Size(w * 0.76f, h * 0.60f), CornerRadius(w * 0.14f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.42f, h * 0.36f); lineTo(w * 0.66f, h * 0.50f); lineTo(w * 0.42f, h * 0.64f); close()
                }
                drawPath(p, tint)
            }

            AuraIconKind.MusicNote -> {
                val p = Path().apply {
                    moveTo(w * 0.38f, h * 0.70f); lineTo(w * 0.38f, h * 0.24f)
                    lineTo(w * 0.78f, h * 0.16f); lineTo(w * 0.78f, h * 0.62f)
                }
                drawPath(p, tint, style = stroke)
                drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.28f, h * 0.74f))
                drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.68f, h * 0.66f))
            }

            AuraIconKind.Library -> {
                drawRoundRect(tint, Offset(w * 0.16f, h * 0.28f), Size(w * 0.68f, h * 0.56f), CornerRadius(w * 0.12f), style = stroke)
                drawLine(tint, Offset(w * 0.26f, h * 0.18f), Offset(w * 0.74f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.50f), Offset(w * 0.66f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.34f, h * 0.66f), Offset(w * 0.54f, h * 0.66f), sw, StrokeCap.Round)
            }

            AuraIconKind.Volume -> {
                val sp = Path().apply {
                    moveTo(w * 0.16f, h * 0.40f); lineTo(w * 0.34f, h * 0.40f)
                    lineTo(w * 0.54f, h * 0.22f); lineTo(w * 0.54f, h * 0.78f)
                    lineTo(w * 0.34f, h * 0.60f); lineTo(w * 0.16f, h * 0.60f); close()
                }
                drawPath(sp, tint)
                drawArc(tint, -42f, 84f, false, Offset(w * 0.48f, h * 0.32f), Size(w * 0.26f, h * 0.36f), style = stroke)
                drawArc(tint, -48f, 96f, false, Offset(w * 0.54f, h * 0.20f), Size(w * 0.36f, h * 0.60f), style = stroke)
            }

            AuraIconKind.Back -> {
                drawLine(tint, Offset(w * 0.66f, h * 0.20f), Offset(w * 0.32f, h * 0.50f), sw * 1.1f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.32f, h * 0.50f), Offset(w * 0.66f, h * 0.80f), sw * 1.1f, StrokeCap.Round)
            }

            AuraIconKind.Sparkles -> {
                val star = Path().apply {
                    moveTo(w * 0.50f, h * 0.12f)
                    quadraticTo(w * 0.54f, h * 0.46f, w * 0.88f, h * 0.50f)
                    quadraticTo(w * 0.54f, h * 0.54f, w * 0.50f, h * 0.88f)
                    quadraticTo(w * 0.46f, h * 0.54f, w * 0.12f, h * 0.50f)
                    quadraticTo(w * 0.46f, h * 0.46f, w * 0.50f, h * 0.12f)
                    close()
                }
                drawPath(star, tint)
            }

            AuraIconKind.Close -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), sw * 1.1f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.76f, h * 0.24f), Offset(w * 0.24f, h * 0.76f), sw * 1.1f, StrokeCap.Round)
            }

            AuraIconKind.Forward10 -> {
                drawArc(tint, -90f, 270f, false, Offset(w * 0.20f, h * 0.24f), Size(w * 0.60f, h * 0.60f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.64f, h * 0.14f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.62f, h * 0.34f), sw, StrokeCap.Round)
            }

            AuraIconKind.Replay10 -> {
                drawArc(tint, -90f, -270f, false, Offset(w * 0.20f, h * 0.24f), Size(w * 0.60f, h * 0.60f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.36f, h * 0.14f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.24f), Offset(w * 0.38f, h * 0.34f), sw, StrokeCap.Round)
            }

            AuraIconKind.Fullscreen -> {
                drawLine(tint, Offset(w * 0.18f, h * 0.38f), Offset(w * 0.18f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.38f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.82f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.82f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.62f), Offset(w * 0.18f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.82f), Offset(w * 0.38f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.62f), Offset(w * 0.82f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.82f), Offset(w * 0.82f, h * 0.82f), sw, StrokeCap.Round)
            }

            AuraIconKind.ExitFullscreen -> {
                drawLine(tint, Offset(w * 0.38f, h * 0.18f), Offset(w * 0.38f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.38f), Offset(w * 0.38f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.18f), Offset(w * 0.62f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.38f), Offset(w * 0.82f, h * 0.38f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.62f), Offset(w * 0.38f, h * 0.62f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.62f), Offset(w * 0.38f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.62f), Offset(w * 0.82f, h * 0.62f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.62f), Offset(w * 0.62f, h * 0.82f), sw, StrokeCap.Round)
            }

            AuraIconKind.Motion -> {
                drawCircle(tint, radius = w * 0.34f, center = Offset(w * 0.50f, h * 0.50f), style = stroke)
                val p = Path().apply {
                    moveTo(w * 0.43f, h * 0.36f); lineTo(w * 0.64f, h * 0.50f); lineTo(w * 0.43f, h * 0.64f); close()
                }
                drawPath(p, tint)
            }

            AuraIconKind.Plus -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.22f), Offset(w * 0.50f, h * 0.78f), sw * 1.1f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.22f, h * 0.50f), Offset(w * 0.78f, h * 0.50f), sw * 1.1f, StrokeCap.Round)
            }

            AuraIconKind.Refresh -> {
                drawArc(tint, -60f, 290f, false, Offset(w * 0.20f, h * 0.20f), Size(w * 0.60f, h * 0.60f), style = stroke)
                drawLine(tint, Offset(w * 0.72f, h * 0.20f), Offset(w * 0.80f, h * 0.34f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.80f, h * 0.34f), Offset(w * 0.64f, h * 0.36f), sw, StrokeCap.Round)
            }

            AuraIconKind.User -> {
                drawCircle(tint, radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.34f), style = stroke)
                drawArc(tint, 195f, 150f, false, Offset(w * 0.20f, h * 0.54f), Size(w * 0.60f, h * 0.44f), style = stroke)
            }

            AuraIconKind.MiniWindow -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.64f), CornerRadius(w * 0.14f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.48f, h * 0.46f), Size(w * 0.28f, h * 0.26f), CornerRadius(w * 0.08f))
            }

            AuraIconKind.ExpandWindow -> {
                // Diagonal outward arrows (restore mini cover back to full spatial stage)
                drawLine(tint, Offset(w * 0.56f, h * 0.44f), Offset(w * 0.82f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.60f, h * 0.18f), Offset(w * 0.82f, h * 0.18f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.82f, h * 0.40f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.44f, h * 0.56f), Offset(w * 0.18f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.60f), Offset(w * 0.18f, h * 0.82f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.18f, h * 0.82f), Offset(w * 0.40f, h * 0.82f), sw, StrokeCap.Round)
            }

            AuraIconKind.DetachLyrics -> {
                // Detached floating lyrics bar over base spatial window
                drawRoundRect(tint.copy(alpha = 0.48f), Offset(w * 0.16f, h * 0.52f), Size(w * 0.68f, h * 0.30f), CornerRadius(w * 0.10f), style = stroke)
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.16f), Size(w * 0.76f, h * 0.28f), CornerRadius(w * 0.10f), style = stroke)
                drawLine(tint, Offset(w * 0.26f, h * 0.30f), Offset(w * 0.74f, h * 0.30f), sw, StrokeCap.Round)
            }

            AuraIconKind.MoonDim -> {
                // Minimalist crescent moon for Cinema Passthrough Dimming
                val p = Path().apply {
                    moveTo(w * 0.58f, h * 0.18f)
                    cubicTo(w * 0.30f, h * 0.20f, w * 0.18f, h * 0.46f, w * 0.28f, h * 0.68f)
                    cubicTo(w * 0.38f, h * 0.86f, w * 0.66f, h * 0.88f, w * 0.82f, h * 0.68f)
                    cubicTo(w * 0.64f, h * 0.72f, w * 0.48f, h * 0.58f, w * 0.48f, h * 0.40f)
                    cubicTo(w * 0.48f, h * 0.30f, w * 0.52f, h * 0.22f, w * 0.58f, h * 0.18f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }

            AuraIconKind.KeySettings -> {
                // Clean key glyph for BYOK Spotify Client ID configuration
                drawCircle(tint, radius = w * 0.20f, center = Offset(w * 0.34f, h * 0.50f), style = stroke)
                drawLine(tint, Offset(w * 0.54f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.70f, h * 0.50f), Offset(w * 0.70f, h * 0.66f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.82f, h * 0.50f), Offset(w * 0.82f, h * 0.62f), sw, StrokeCap.Round)
            }
        }
    }
}
