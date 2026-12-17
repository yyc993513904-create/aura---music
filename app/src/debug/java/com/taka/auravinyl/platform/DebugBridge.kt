package com.taka.auravinyl.platform

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.taka.auravinyl.data.BilibiliAuthManager
import com.taka.auravinyl.data.SpotifyApiClient
import com.taka.auravinyl.media.MediaBridge
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference

object DebugBridge {
    private const val TAG = "AuraDebug"
    const val ACTION = "com.taka.auravinyl.DEBUG_ACTION"

    @Volatile
    private var rootViewRef: WeakReference<View>? = null
    @Volatile
    private var lyricsViewRef: WeakReference<View>? = null
    @Volatile
    private var mediaBridgeRef: WeakReference<MediaBridge>? = null
    @Volatile
    var onSelectTab: ((Int) -> Unit)? = null
    @Volatile
    var onSelectSubPanel: ((Int) -> Unit)? = null
    @Volatile
    var onSearchQuery: ((String) -> Unit)? = null
    @Volatile
    var onOpenMv: (() -> Unit)? = null
    @Volatile
    var onToggleMotion: (() -> Unit)? = null
    @Volatile
    var onToggleBilingual: (() -> Unit)? = null
    @Volatile
    var onToggleMvFullscreen: (() -> Unit)? = null
    @Volatile
    var onToggleMiniMode: (() -> Unit)? = null
    @Volatile
    var onToggleMiniOverlay: (() -> Unit)? = null
    @Volatile
    var onOpenBiliDialog: ((Boolean) -> Unit)? = null
    @Volatile
    var onOpenLiked: (() -> Unit)? = null
    @Volatile
    var onOpenPlaylist: ((Int) -> Unit)? = null
    @Volatile
    var onOpenCurated: ((Int) -> Unit)? = null
    @Volatile
    var onToggleFloatingLyrics: (() -> Unit)? = null
    @Volatile
    var onToggleCinemaDim: (() -> Unit)? = null
    @Volatile
    var onOpenByokDialog: ((Boolean) -> Unit)? = null
    @Volatile
    var onOpenSanctuaryDialog: ((Boolean) -> Unit)? = null
    @Volatile
    var onSetSoundstage: ((Int) -> Unit)? = null
    @Volatile
    var onSetAmbientScene: ((Int) -> Unit)? = null
    @Volatile
    var onEnterCompanion: ((Boolean) -> Unit)? = null
    @Volatile
    var onPlayQuickIndex: ((Int) -> Unit)? = null
    @Volatile
    var onDumpState: (() -> String)? = null

    private var registered = false

    fun attachView(view: View) {
        rootViewRef = WeakReference(view)
    }

    fun attachLyricsView(view: View) {
        lyricsViewRef = WeakReference(view)
    }

    fun attachMediaBridge(bridge: MediaBridge) {
        mediaBridgeRef = WeakReference(bridge)
    }

    fun register(appContext: Context) {
        if (registered) return
        registered = true
        val filter = IntentFilter(ACTION)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                handleIntent(context, intent)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            appContext.registerReceiver(receiver, filter)
        }
    }

    fun handleIntent(context: Context, intent: Intent) {
        val cmd = intent.getStringExtra("cmd") ?: return
        Log.i(TAG, "Received cmd=$cmd")
        when (cmd) {
                    "capture" -> {
                        val name = intent.getStringExtra("name") ?: "capture.png"
                        captureWindow(context, name, rootViewRef?.get()?.rootView)
                    }
                    "capture_lyrics" -> {
                        val name = intent.getStringExtra("name") ?: "capture_lyrics.png"
                        captureWindow(context, name, lyricsViewRef?.get()?.rootView)
                    }
                    "probe_spotify" -> {
                        val mb = mediaBridgeRef?.get()
                        if (mb == null) {
                            Log.w(TAG, "probe_spotify: mediaBridge null")
                            return
                        }
                        val st = mb.state.value
                        val br = mb.browserState.value
                        Log.i(TAG, "PROBE session=${st.packageName} playing=${st.isPlaying} title='${st.title}' artist='${st.artist}' queueSize=${st.queue.size} supportsSearch=${st.supportsPlayFromSearch}")
                        Log.i(TAG, "PROBE actions: like=${st.likeAction?.name}(liked=${st.isLiked}) shuffle=${st.shuffleAction?.name} repeat=${st.repeatAction?.name} radio=${st.radioAction?.name}")
                        st.queue.take(5).forEachIndexed { i, q ->
                            Log.i(TAG, "PROBE queue[$i]: id=${q.queueId} active=${q.isActive} title='${q.title}' sub='${q.subtitle}' hasBmp=${q.artwork != null} uri=${q.artworkUri}")
                        }
                        Log.i(TAG, "PROBE browser: status=${br.status} root='${br.rootId}' items=${br.items.size}")
                        br.items.take(8).forEachIndexed { i, it ->
                            Log.i(TAG, "PROBE browserItem[$i]: id=${it.mediaId} title='${it.title}' sub='${it.subtitle}' browse=${it.isBrowsable} play=${it.isPlayable}")
                        }
                    }
                    "play_search" -> {
                        val title = intent.getStringExtra("title") ?: intent.getStringExtra("q") ?: ""
                        val artist = intent.getStringExtra("artist") ?: ""
                        val ok = mediaBridgeRef?.get()?.playInSpotifyBackground(title, artist) ?: false
                        Log.i(TAG, "play_search('$title', '$artist') -> $ok")
                    }
                    "skip_queue" -> {
                        val idx = intent.getIntExtra("idx", 1)
                        val q = mediaBridgeRef?.get()?.state?.value?.queue.orEmpty()
                        if (idx in q.indices) {
                            mediaBridgeRef?.get()?.skipToQueueItem(q[idx].queueId)
                            Log.i(TAG, "skip_queue($idx) -> ${q[idx].title}")
                        }
                    }
                    "tab" -> {
                        val idx = intent.getIntExtra("idx", 0)
                        Handler(Looper.getMainLooper()).post { onSelectTab?.invoke(idx) }
                    }
                    "subpanel" -> {
                        val idx = intent.getIntExtra("idx", 0)
                        Handler(Looper.getMainLooper()).post { onSelectSubPanel?.invoke(idx) }
                    }
                    "search" -> {
                        val q = intent.getStringExtra("q") ?: ""
                        Handler(Looper.getMainLooper()).post { onSearchQuery?.invoke(q) }
                    }
                    "open_mv" -> {
                        Handler(Looper.getMainLooper()).post { onOpenMv?.invoke() }
                    }
                    "toggle_motion" -> {
                        Handler(Looper.getMainLooper()).post { onToggleMotion?.invoke() }
                    }
                    "toggle_bilingual" -> {
                        Handler(Looper.getMainLooper()).post { onToggleBilingual?.invoke() }
                    }
                    "toggle_mv_full" -> {
                        Handler(Looper.getMainLooper()).post { onToggleMvFullscreen?.invoke() }
                    }
                    "toggle_mini" -> {
                        Handler(Looper.getMainLooper()).post { onToggleMiniMode?.invoke() }
                    }
                    "toggle_mini_overlay" -> {
                        Handler(Looper.getMainLooper()).post { onToggleMiniOverlay?.invoke() }
                    }
                    "open_bili" -> {
                        val show = intent.getStringExtra("arg") != "0"
                        Handler(Looper.getMainLooper()).post { onOpenBiliDialog?.invoke(show) }
                    }
                    "open_liked" -> {
                        Handler(Looper.getMainLooper()).post { onOpenLiked?.invoke() }
                    }
                    "open_playlist" -> {
                        val idx = intent.getIntExtra("idx", 0)
                        Handler(Looper.getMainLooper()).post { onOpenPlaylist?.invoke(idx) }
                    }
                    "open_curated" -> {
                        val idx = intent.getIntExtra("idx", 0)
                        Handler(Looper.getMainLooper()).post { onOpenCurated?.invoke(idx) }
                    }
                    "toggle_floating_lyrics" -> {
                        Handler(Looper.getMainLooper()).post { onToggleFloatingLyrics?.invoke() }
                    }
                    "toggle_cinema_dim" -> {
                        Handler(Looper.getMainLooper()).post { onToggleCinemaDim?.invoke() }
                    }
                    "open_byok" -> {
                        val show = intent.getStringExtra("arg") != "0"
                        Handler(Looper.getMainLooper()).post { onOpenByokDialog?.invoke(show) }
                    }
                    "play_pause" -> {
                        mediaBridgeRef?.get()?.togglePlayPause()
                        Log.i(TAG, "play_pause triggered")
                    }
                    "dump_state" -> {
                        val info = onDumpState?.invoke().orEmpty()
                        val st = mediaBridgeRef?.get()?.state?.value
                        Log.i(TAG, "DUMP_STATE $info mediaId='${st?.mediaId}' playing=${st?.isPlaying} liked=${st?.isLiked} shuffle=${st?.isShuffleActive} repeatMode=${st?.repeatMode}(${st?.repeatLabel})")
                    }
                    "bili_status" -> {
                        val bs = BilibiliAuthManager.state.value
                        Log.i(TAG, "BILI_STATUS connected=${bs.isConnected} uname=${bs.uname} vip=${bs.isVip} label=${bs.vipLabel}")
                    }
                    "spotify_auth_url" -> {
                        val url = SpotifyApiClient.buildAuthorizeUrl(context)
                        Log.i(TAG, "SPOTIFY_AUTH_URL=$url")
                    }
                    "spotify_callback" -> {
                        val url = intent.getStringExtra("url") ?: return
                        SpotifyApiClient.handleCallbackUri(context, android.net.Uri.parse(url))
                    }
                    "spotify_import_tokens" -> {
                        val access = intent.getStringExtra("access") ?: ""
                        val refresh = intent.getStringExtra("refresh") ?: ""
                        val exp = intent.getLongExtra("expires_in", 3600L)
                        SpotifyApiClient.importTokens(context, access, refresh, exp)
                    }
                    "spotify_status" -> {
                        val st = SpotifyApiClient.state.value
                        Log.i(
                            TAG,
                            "SPOTIFY_STATUS connected=${st.isConnected} user=${st.profile?.displayName} " +
                                "premium=${st.profile?.isPremium} playlists=${st.userPlaylists.size} " +
                                "liked=${st.likedTotal} recent=${st.recentlyPlayed.size} err=${st.lastError}"
                        )
                    }
                    "test_connect" -> {
                        val uri = intent.getStringExtra("arg") ?: "spotify:track:0VjIjW4GlUZAMYd2vXMi3b"
                        Thread {
                            val res = kotlinx.coroutines.runBlocking {
                                SpotifyApiClient.playViaConnect(context, trackUris = listOf(uri))
                            }
                            Log.i(TAG, "TEST_CONNECT($uri) -> $res")
                        }.start()
                    }
                    "sanctuary" -> {
                        val show = (intent.getStringExtra("arg") ?: "1") != "0"
                        Handler(Looper.getMainLooper()).post { onOpenSanctuaryDialog?.invoke(show) }
                    }
                    "soundstage" -> {
                        val idx = intent.getStringExtra("arg")?.toIntOrNull() ?: 1
                        Handler(Looper.getMainLooper()).post { onSetSoundstage?.invoke(idx) }
                    }
                    "ambient" -> {
                        val idx = intent.getStringExtra("arg")?.toIntOrNull() ?: 1
                        Handler(Looper.getMainLooper()).post { onSetAmbientScene?.invoke(idx) }
                    }
                    "companion" -> {
                        val withRain = (intent.getStringExtra("arg") ?: "0") == "1"
                        Handler(Looper.getMainLooper()).post { onEnterCompanion?.invoke(withRain) }
                    }
                    "play_quick" -> {
                        val idx = intent.getStringExtra("arg")?.toIntOrNull() ?: 0
                        Handler(Looper.getMainLooper()).post { onPlayQuickIndex?.invoke(idx) }
                    }
                }
    }

    private fun findActivity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    private fun captureWindow(context: Context, fileName: String, targetView: View?) {
        val view = targetView
        if (view == null || view.width <= 0 || view.height <= 0) {
            Log.w(TAG, "captureWindow($fileName): view unavailable")
            return
        }
        val outFile = File(context.getExternalFilesDir(null), fileName)
        val activity = findActivity(view.context)
        val window = activity?.window

        val w = view.width
        val h = view.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        fun saveBitmap(bmp: Bitmap, method: String) {
            runCatching {
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                Log.i(TAG, "CAPTURE_OK ($method) ${w}x${h} -> ${outFile.absolutePath}")
            }.onFailure { e ->
                Log.e(TAG, "CAPTURE_SAVE_FAIL", e)
            }
            bmp.recycle()
        }

        fun drawWithTextures(root: View, targetCanvas: Canvas) {
            root.draw(targetCanvas)
            // Composite hardware TextureView frames (e.g. MV Cinema) into software capture
            val rootLoc = IntArray(2)
            root.getLocationInWindow(rootLoc)
            fun walk(v: View) {
                if (v is TextureView && v.isAttachedToWindow && v.isShown && v.isAvailable && v.surfaceTexture != null && v.width > 0 && v.height > 0) {
                    runCatching {
                        val tvBmp = v.getBitmap(v.width, v.height)
                        if (tvBmp != null) {
                            val loc = IntArray(2)
                            v.getLocationInWindow(loc)
                            val left = (loc[0] - rootLoc[0]).toFloat()
                            val top = (loc[1] - rootLoc[1]).toFloat()
                            val corner = 24f * v.resources.displayMetrics.density
                            val clipPath = android.graphics.Path().apply {
                                addRoundRect(
                                    left,
                                    top,
                                    left + v.width,
                                    top + v.height,
                                    corner,
                                    corner,
                                    android.graphics.Path.Direction.CW
                                )
                            }
                            targetCanvas.save()
                            targetCanvas.clipPath(clipPath)
                            targetCanvas.drawBitmap(tvBmp, left, top, null)
                            targetCanvas.restore()
                            tvBmp.recycle()
                        }
                    }
                } else if (v is ViewGroup) {
                    for (i in 0 until v.childCount) walk(v.getChildAt(i))
                }
            }
            walk(root)
        }

        if (window != null) {
            runCatching {
                PixelCopy.request(
                    window,
                    bitmap,
                    { result ->
                        if (result == PixelCopy.SUCCESS) {
                            saveBitmap(bitmap, "PixelCopy")
                        } else {
                            Log.w(TAG, "PixelCopy failed code=$result, fallback to View.draw")
                            val canvas = Canvas(bitmap)
                            drawWithTextures(view, canvas)
                            saveBitmap(bitmap, "ViewDrawFallback")
                        }
                    },
                    Handler(Looper.getMainLooper())
                )
                return
            }
        }

        Handler(Looper.getMainLooper()).post {
            val canvas = Canvas(bitmap)
            drawWithTextures(view, canvas)
            saveBitmap(bitmap, "ViewDraw")
        }
    }
}
