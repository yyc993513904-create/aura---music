package com.taka.auravinyl.content

import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.net.Uri
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.SliderDefaults
import com.pico.spatial.ui.design.Text
import com.taka.auravinyl.data.ResolvedVideoStream
import kotlinx.coroutines.delay

/**
 * Hardware-accelerated native spatial MV theater player powered by AndroidX Media3 ExoPlayer.
 * Supports Bilibili DASH 1080P / 1080P+ / 1080P60 / 4K dual-track (video + high-bitrate audio)
 * real-time merging via MergingMediaSource as well as progressive MP4 / Apple MV streams.
 */
@OptIn(UnstableApi::class)
@Composable
fun SpatialVideoTheater(
    stream: ResolvedVideoStream?,
    isLoadingStream: Boolean,
    errorMessage: String?,
    accentColor: Color,
    isFullscreen: Boolean = false,
    isCinemaDimmed: Boolean = false,
    isInteractive: Boolean = true,
    initialSeekMs: Long = 0L,
    volumeFraction: Float = 0.6f,
    onSetVolume: ((Float) -> Unit)? = null,
    onPositionChanged: (Long) -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onToggleCinemaDim: (() -> Unit)? = null,
    onSelectQuality: ((Int) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onPlaybackStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var surfaceRef by remember { mutableStateOf<Surface?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var videoW by remember { mutableIntStateOf(16) }
    var videoH by remember { mutableIntStateOf(9) }
    var showHud by remember { mutableStateOf(true) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    var hudTick by remember { mutableIntStateOf(0) }

    fun updateTransform(tv: TextureView?, vw: Int, vh: Int) {
        if (tv == null || tv.width <= 0 || tv.height <= 0 || vw <= 0 || vh <= 0) return
        val viewRatio = tv.width.toFloat() / tv.height.toFloat()
        val videoRatio = vw.toFloat() / vh.toFloat()
        val sx: Float
        val sy: Float
        if (videoRatio > viewRatio) {
            sx = 1f
            sy = viewRatio / videoRatio
        } else {
            sx = videoRatio / viewRatio
            sy = 1f
        }
        val m = Matrix()
        m.setScale(sx, sy, tv.width / 2f, tv.height / 2f)
        tv.setTransform(m)
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoW = videoSize.width
                    videoH = videoSize.height
                    textureViewRef?.let { tv -> tv.post { updateTransform(tv, videoW, videoH) } }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        if (!isPrepared) {
                            isPrepared = true
                            onPlaybackStarted()
                        }
                        val dur = exoPlayer.duration
                        if (dur > 0 && dur != C.TIME_UNSET) durationMs = dur
                    }
                    Player.STATE_ENDED -> {
                        isPlaying = false
                        showHud = true
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.w("AuraVideo", "ExoPlayer error code=${error.errorCode} msg=${error.message} cause=${error.cause?.message}")
                playerError = "该高清源加载受限，请点重试或换右侧其他 MV"
                isPrepared = false
                isPlaying = false
                showHud = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.clearVideoSurface() }
            runCatching { exoPlayer.release() }
            runCatching { surfaceRef?.release() }
            surfaceRef = null
        }
    }

    // Bind surface whenever TextureView becomes available
    LaunchedEffect(surfaceRef) {
        exoPlayer.setVideoSurface(surfaceRef)
    }

    // Pause video cleanly when headset goes to sleep (saves battery & decoder)
    LaunchedEffect(isInteractive) {
        if (!isInteractive && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    // Load / switch media source cleanly (supports both single MP4 & Bilibili 1080P+/4K DASH dual-track merge!)
    LaunchedEffect(stream) {
        showQualityMenu = false
        isPrepared = false
        isPlaying = false
        durationMs = 0L
        positionMs = initialSeekMs.coerceAtLeast(0L)
        playerError = null
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        val activeStream = stream ?: return@LaunchedEffect
        runCatching {
            val ua = activeStream.headers["User-Agent"]
                ?: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            val extraHeaders = activeStream.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(12_000)
                .setDefaultRequestProperties(extraHeaders)

            val videoSource = ProgressiveMediaSource.Factory(httpFactory)
                .createMediaSource(MediaItem.fromUri(Uri.parse(activeStream.url)))

            if (!activeStream.audioUrl.isNullOrBlank()) {
                val audioSource = ProgressiveMediaSource.Factory(httpFactory)
                    .createMediaSource(MediaItem.fromUri(Uri.parse(activeStream.audioUrl)))
                exoPlayer.setMediaSource(MergingMediaSource(true, videoSource, audioSource))
            } else {
                exoPlayer.setMediaSource(videoSource)
            }
            if (initialSeekMs > 1500L) {
                exoPlayer.seekTo(initialSeekMs)
            }
            exoPlayer.setVideoSurface(surfaceRef)
            exoPlayer.playWhenReady = true
            exoPlayer.prepare()
        }.onFailure { e ->
            Log.w("AuraVideo", "ExoPlayer prepare failed", e)
            playerError = "视频流初始化失败，请切换备选源"
        }
    }

    // Progress ticker (halts when paused or headset asleep)
    LaunchedEffect(isPlaying, isPrepared, isInteractive) {
        while (isPlaying && isPrepared && isInteractive) {
            if (!isDragging) {
                val cur = exoPlayer.currentPosition
                if (cur >= 0L) {
                    positionMs = cur
                    onPositionChanged(cur)
                }
                val dur = exoPlayer.duration
                if (dur > 0L && dur != C.TIME_UNSET) durationMs = dur
            }
            delay(250)
        }
    }

    LaunchedEffect(showHud, isPlaying, showQualityMenu, hudTick, isDragging) {
        if (showHud && isPlaying && !showQualityMenu && !isDragging) {
            delay(4500)
            showHud = false
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF070910))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (showQualityMenu) {
                    showQualityMenu = false
                } else {
                    showHud = !showHud
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    val cornerPx = 24f * ctx.resources.displayMetrics.density
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            outline.setRoundRect(0, 0, v.width, v.height, cornerPx)
                        }
                    }
                    clipToOutline = true
                    textureViewRef = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            surfaceRef = Surface(st)
                            updateTransform(this@apply, videoW, videoH)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                            updateTransform(this@apply, videoW, videoH)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching { exoPlayer.clearVideoSurface() }
                            runCatching { surfaceRef?.release() }
                            surfaceRef = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            }
        )

        // Loading / Error overlay
        val displayError = errorMessage ?: playerError
        if (isLoadingStream || (stream != null && !isPrepared && displayError == null)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveAudioWaveBars(
                        isPlaying = true,
                        color = accentColor,
                        barCount = 5,
                        height = 28.dp,
                        barWidth = 4.dp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (isLoadingStream) "正在解析超清 MV 流..." else "缓冲 ${stream?.qualityLabel ?: "高清"} 画质中...",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }
        } else if (displayError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AuraIcon(AuraIconKind.Video, tint = Color.White.copy(alpha = 0.55f), size = 42.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = displayError,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 14.sp
                    )
                    if (onRetry != null) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(100.dp))
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AuraIcon(AuraIconKind.Refresh, tint = Color.White, size = 14.dp)
                            Text("重试加载", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }
        } else if (stream == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AuraIcon(AuraIconKind.Video, tint = Color.White.copy(alpha = 0.40f), size = 48.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "从右侧选择一个 MV 或在上方搜索",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Floating visionOS cinema HUD (hidden during stream loading/error to avoid double overlays)
        AnimatedVisibility(
            visible = (showHud || !isPlaying) && stream != null && isPrepared && !isLoadingStream && displayError == null,
            enter = if (isInteractive) fadeIn() else EnterTransition.None,
            exit = if (isInteractive) fadeOut() else ExitTransition.None,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top gradient bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stream?.title.orEmpty(),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val hasMultiQualities = (stream?.availableQualities?.size ?: 0) > 1 && onSelectQuality != null
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(
                                    if ((stream?.qn ?: 0) >= 112) Color(0xFFFB7299).copy(alpha = 0.34f)
                                    else accentColor.copy(alpha = 0.28f)
                                )
                                .border(
                                    1.dp,
                                    if ((stream?.qn ?: 0) >= 112) Color(0xFFFB7299).copy(alpha = 0.80f)
                                    else accentColor.copy(alpha = 0.65f),
                                    RoundedCornerShape(100.dp)
                                )
                                .clickable(enabled = hasMultiQualities) { showQualityMenu = !showQualityMenu }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = stream?.qualityLabel ?: "HD",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                        if (onToggleCinemaDim != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .auraHover()
                                    .background(
                                        if (isCinemaDimmed) accentColor.copy(alpha = 0.34f)
                                        else Color.White.copy(alpha = 0.14f)
                                    )
                                    .border(
                                        1.dp,
                                        if (isCinemaDimmed) accentColor.copy(alpha = 0.78f)
                                        else Color.White.copy(alpha = 0.24f),
                                        RoundedCornerShape(100.dp)
                                    )
                                    .clickable {
                                        hudTick++
                                        onToggleCinemaDim()
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AuraIcon(
                                    AuraIconKind.MoonDim,
                                    tint = if (isCinemaDimmed) Color.White else Color.White.copy(alpha = 0.85f),
                                    size = 13.dp
                                )
                                Text(
                                    text = if (isCinemaDimmed) "已压暗" else "暗场",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        }
                        GlassCircleButton(
                            size = 36.dp,
                            containerColor = Color.White.copy(alpha = 0.16f),
                            borderColor = Color.White.copy(alpha = 0.28f),
                            onClick = onToggleFullscreen
                        ) {
                            AuraIcon(
                                if (isFullscreen) AuraIconKind.ExitFullscreen else AuraIconKind.Fullscreen,
                                tint = Color.White,
                                size = 16.dp
                            )
                        }
                    }
                }

                // Floating Quality Selector Popover (4K / 1080P60 / 1080P+ / 1080P / 720P)
                if (showQualityMenu && stream != null && onSelectQuality != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 56.dp, end = 64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xE80D1220))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        stream.availableQualities.forEach { (qn, label) ->
                            val isSel = qn == stream.qn
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .auraHover()
                                    .background(if (isSel) accentColor.copy(alpha = 0.28f) else Color.Transparent)
                                    .clickable {
                                        showQualityMenu = false
                                        if (!isSel) onSelectQuality(qn)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (isSel) "✓ $label" else label,
                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.78f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Bottom playback controls + seek bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val liveFrac = if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val shownFrac = if (isDragging) dragFraction else liveFrac

                    Slider(
                        value = shownFrac,
                        onValueChange = { f ->
                            isDragging = true
                            dragFraction = f
                        },
                        onValueChangeFinished = {
                            val target = (dragFraction * durationMs).toLong()
                            exoPlayer.seekTo(target)
                            positionMs = target
                            isDragging = false
                        },
                        sliderSpec = SliderDefaults.sliderSpec(
                            thumbAreaSize = 36.dp,
                            thumbSize = 15.dp,
                            thumbPressedSize = 22.dp,
                            thumbHoverSize = 20.dp,
                            trackHeight = 7.dp
                        ),
                        colors = SliderDefaults.sliderColors(
                            progressColor = Color.White,
                            trackColor = Color.White.copy(alpha = 0.24f),
                            thumbColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${formatDurationMs(if (isDragging) (dragFraction * durationMs).toLong() else positionMs)} / ${formatDurationMs(durationMs)}",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassCircleButton(
                                size = 38.dp,
                                onClick = {
                                    hudTick++
                                    val t = (positionMs - 10_000L).coerceAtLeast(0L)
                                    exoPlayer.seekTo(t)
                                    positionMs = t
                                }
                            ) {
                                AuraIcon(AuraIconKind.Replay10, tint = Color.White, size = 18.dp)
                            }
                            GlassCircleButton(
                                size = 46.dp,
                                containerColor = Color.White.copy(alpha = 0.92f),
                                borderColor = Color.White,
                                onClick = {
                                    hudTick++
                                    if (!isPrepared) return@GlassCircleButton
                                    if (isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                            exoPlayer.seekTo(0L)
                                            positionMs = 0L
                                        }
                                        onPlaybackStarted()
                                        exoPlayer.play()
                                    }
                                }
                            ) {
                                AuraIcon(
                                    if (isPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                                    tint = Color(0xFF0A0D16),
                                    size = 20.dp
                                )
                            }
                            GlassCircleButton(
                                size = 38.dp,
                                onClick = {
                                    hudTick++
                                    val t = (positionMs + 10_000L).coerceAtMost(durationMs)
                                    exoPlayer.seekTo(t)
                                    positionMs = t
                                }
                            ) {
                                AuraIcon(AuraIconKind.Forward10, tint = Color.White, size = 18.dp)
                            }
                        }
                        if (onSetVolume != null) {
                            Row(
                                modifier = Modifier.width(if (isFullscreen) 172.dp else 132.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AuraIcon(AuraIconKind.Volume, tint = Color.White.copy(alpha = 0.80f), size = 16.dp)
                                Slider(
                                    value = volumeFraction,
                                    onValueChange = {
                                        hudTick++
                                        onSetVolume(it)
                                    },
                                    sliderSpec = SliderDefaults.sliderSpec(
                                        thumbAreaSize = 26.dp,
                                        thumbSize = 11.dp,
                                        thumbPressedSize = 16.dp,
                                        thumbHoverSize = 14.dp,
                                        trackHeight = 4.dp
                                    ),
                                    colors = SliderDefaults.sliderColors(
                                        progressColor = Color.White.copy(alpha = 0.94f),
                                        trackColor = Color.White.copy(alpha = 0.24f),
                                        thumbColor = Color.White
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Spacer(Modifier.width(72.dp))
                        }
                    }
                }
            }
        }
    }
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format("%d:%02d", m, s)
}
