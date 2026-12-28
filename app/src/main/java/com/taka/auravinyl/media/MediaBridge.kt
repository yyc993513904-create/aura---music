package com.taka.auravinyl.media

import com.taka.auravinyl.content.supportedPlayer

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class AmbientPalette(
    val primary: Color = Color(0xFF4F46E5),
    val secondary: Color = Color(0xFF0EA5E9),
    val tertiary: Color = Color(0xFFEC4899),
    val accent: Color = Color(0xFFA5B4FC),
    val deepBase: Color = Color(0xFF0C1020),
)

data class MediaSourceInfo(
    val packageName: String,
    val displayName: String,
    val isPlaying: Boolean,
)

data class QueueTrack(
    val queueId: Long,
    val title: String,
    val subtitle: String,
    val mediaId: String,
    val artwork: Bitmap?,
    val artworkUri: String?,
    val isActive: Boolean,
)

data class CustomActionSlot(
    val action: String,
    val name: String,
    val extras: Bundle?,
)

data class BrowserMediaItem(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val iconUri: String?,
    val iconBitmap: Bitmap?,
    val isBrowsable: Boolean,
    val isPlayable: Boolean,
)

data class SpotifyBrowserState(
    val status: String = "idle", // idle, connecting, connected, rejected
    val rootId: String = "",
    val currentParentId: String = "",
    val breadcrumb: List<Pair<String, String>> = emptyList(),
    val items: List<BrowserMediaItem> = emptyList(),
)

data class NowPlayingState(
    val hasListenerPermission: Boolean = false,
    val hasActiveSession: Boolean = false,
    val packageName: String = "",
    val sourceName: String = "Spotify",
    val mediaId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artwork: Bitmap? = null,
    val highResArtworkUrl: String? = null,
    val palette: AmbientPalette = AmbientPalette(),
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val basePositionMs: Long = 0L,
    val lastPositionUpdateElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val volumeFraction: Float = 0.6f,
    val availableSources: List<MediaSourceInfo> = emptyList(),
    val queue: List<QueueTrack> = emptyList(),
    val activeQueueItemId: Long = -1L,
    val isLiked: Boolean = false,
    val likeAction: CustomActionSlot? = null,
    val shuffleAction: CustomActionSlot? = null,
    val isShuffleActive: Boolean = false,
    val repeatAction: CustomActionSlot? = null,
    val repeatLabel: String = "",
    val repeatMode: Int = 0, // 0 = off, 1 = all, 2 = one
    val radioAction: CustomActionSlot? = null,
    val supportsPlayFromSearch: Boolean = false,
    val lastActionHint: String = "",
    val recordingYear: Int? = null,
) {
    fun currentPositionMs(): Long {
        if (durationMs <= 0L) return max(0L, basePositionMs)
        val raw = if (isPlaying && lastPositionUpdateElapsedMs > 0L) {
            val delta = max(0L, SystemClock.elapsedRealtime() - lastPositionUpdateElapsedMs)
            basePositionMs + (delta * playbackSpeed).toLong()
        } else {
            basePositionMs
        }
        return raw.coerceIn(0L, durationMs)
    }

    val trackKey: String
        get() = "${title.trim()}|${artist.trim()}|${album.trim()}"
}

class MediaBridge(private val appContext: Context) {

    companion object {
        private const val TAG = "AuraMediaBridge"
    }

    private val sessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager =
        appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val listenerComponent =
        ComponentName(appContext, SpatialMediaListenerService::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(NowPlayingState(volumeFraction = readVolumeFraction()))
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    private val _isInteractive = MutableStateFlow(runCatching { powerManager.isInteractive }.getOrDefault(true))
    val isInteractive: StateFlow<Boolean> = _isInteractive.asStateFlow()

    private val _browserState = MutableStateFlow(SpotifyBrowserState())
    val browserState: StateFlow<SpotifyBrowserState> = _browserState.asStateFlow()

    private var activeControllers: List<MediaController> = emptyList()
    private var currentController: MediaController? = null
    private var preferredPackage: String? = null
    private var spotifyDispatchJob: Job? = null
    private data class SessionArtwork(val source:String, val id:String, val title:String,
                                      val artist:String, val album:String, val generation:Int)
    private var lastArtwork: SessionArtwork? = null
    private var cachedPalette: AmbientPalette = AmbientPalette()
    private var spotifyBrowser: MediaBrowser? = null
    private var subscribedBrowserId: String? = null
    private var systemReceiverRegistered = false
    private var sessionsRegistered = false

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "android.media.VOLUME_CHANGED_ACTION" -> syncVolume()
                Intent.ACTION_SCREEN_OFF -> _isInteractive.value = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    _isInteractive.value = true
                    syncVolume()
                }
            }
        }
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishCurrentController()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishCurrentController()
        }

        override fun onQueueChanged(queue: MutableList<android.media.session.MediaSession.QueueItem>?) {
            publishCurrentController()
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            if (sessionsRegistered) {
                if (isNotificationListenerEnabled()) updateControllers(controllers ?: emptyList())
                else clearMediaAccess()
            }
        }

    fun start() {
        if (!systemReceiverRegistered) {
            runCatching {
                val filter = IntentFilter().apply {
                    addAction("android.media.VOLUME_CHANGED_ACTION")
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }
                appContext.registerReceiver(systemEventReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                systemReceiverRegistered = true
            }
        }
        _isInteractive.value = runCatching { powerManager.isInteractive }.getOrDefault(true)
        refreshSessions()
    }

    fun stop() {
        cancelSpotifyDispatch()
        if (systemReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(systemEventReceiver) }
            systemReceiverRegistered = false
        }
        clearMediaAccess()
    }

    private fun clearMediaAccess() {
        if (sessionsRegistered) runCatching {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        }
        sessionsRegistered = false
        activeControllers = emptyList()
        detachController()
        disconnectSpotifyBrowser()
        publishNoAccess()
    }

    private fun publishNoAccess() {
        _state.value = NowPlayingState(
            packageName = preferredPackage.orEmpty(),
            sourceName = preferredPackage?.let { friendlySourceName(it) } ?: "Spotify",
            volumeFraction = readVolumeFraction()
        )
    }

    fun refreshSessions() {
        if (!isNotificationListenerEnabled()) {
            clearMediaAccess()
            return
        }
        runCatching {
            if (!sessionsRegistered) {
                sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
                sessionsRegistered = true
                connectSpotifyBrowser()
            }
            val controllers = sessionManager.getActiveSessions(listenerComponent)
            updateControllers(controllers)
        }.onFailure {
            clearMediaAccess()
        }
    }

    // All transports, including the remote journey controls, share this main-thread owner.
    fun cancelSpotifyDispatch() {
        spotifyDispatchJob?.cancel()
        spotifyDispatchJob = null
    }

    fun launchSpotifyPlayback(scope: CoroutineScope, playback: suspend () -> Unit) {
        selectSource("com.spotify.music")
        spotifyDispatchJob = scope.launch { playback() }
    }

    fun selectSource(packageName: String) {
        cancelSpotifyDispatch()
        preferredPackage = packageName
        if(sessionsRegistered) updateControllers(activeControllers) else publishNoAccess()
    }

    // Only the chosen player's *local* controller may receive this request.
    internal fun localSession(pkg: String): Boolean {
        val c = currentController ?: return false
        return sessionsRegistered && c.packageName == pkg && runCatching {
            c.playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL
        }.getOrDefault(false)
    }

    internal fun requestRecording(pkg: String, uri: String, mediaId: String, resume: Boolean): Boolean {
        if (preferredPackage != pkg || !localSession(pkg)) return false
        val controller = currentController ?: return false
        return runCatching {
            val actions = controller.playbackState?.actions ?: 0L
            val control = controller.transportControls
            when {
                resume -> control.play()
                actions and PlaybackState.ACTION_PLAY_FROM_URI != 0L ->
                    control.playFromUri(Uri.parse(uri), null)
                actions and PlaybackState.ACTION_PLAY_FROM_MEDIA_ID != 0L ->
                    control.playFromMediaId(mediaId, null)
                else -> return false
            }
            true
        }.getOrDefault(false)
    }

    fun cycleSource() {
        val list = _state.value.availableSources.filter { supportedPlayer(it.packageName) }
        if (list.size <= 1) return
        val idx = list.indexOfFirst { it.packageName == _state.value.packageName }
        val next = list[(idx + 1) % list.size]
        selectSource(next.packageName)
    }

    // Only an attached, matching session can receive commands from either room.
    // A successful result means Android accepted the command, not that the track advanced.
    fun dispatchImmersive(expected: String, command: Int): Boolean {
        if (!supportedPlayer(expected) || !sessionsRegistered || command !in 1..3) return false
        val session = currentController ?: return false
        val state = _state.value
        if (!state.hasListenerPermission || !state.hasActiveSession ||
            state.packageName != expected || session.packageName != expected) return false
        return try {
            if (!isNotificationListenerEnabled()) return false
            val playback = session.playbackState ?: return false
            val controls = session.transportControls
            cancelSpotifyDispatch()
            when (command) {
                1 -> controls.skipToPrevious()
                2 -> if (playback.state == PlaybackState.STATE_PLAYING ||
                    playback.state == PlaybackState.STATE_BUFFERING) controls.pause() else controls.play()
                3 -> controls.skipToNext()
            }
            true
        } catch (_: RuntimeException) { false }
    }

    fun togglePlayPause() {
        cancelSpotifyDispatch()
        val ctrl = currentController ?: return
        val pb = ctrl.playbackState
        if (pb?.state == PlaybackState.STATE_PLAYING) {
            ctrl.transportControls.pause()
        } else {
            ctrl.transportControls.play()
        }
    }

    fun pauseIfPlaying(): Boolean {
        cancelSpotifyDispatch()
        val ctrl = currentController ?: return false
        return if (ctrl.playbackState?.state == PlaybackState.STATE_PLAYING) {
            ctrl.transportControls.pause()
            true
        } else {
            false
        }
    }

    fun resumePlayback() {
        cancelSpotifyDispatch()
        currentController?.transportControls?.play()
    }

    fun resumeSpotifyPlayback() {
        findSpotifyController()?.transportControls?.play()
    }

    fun skipNext() {
        cancelSpotifyDispatch()
        currentController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        cancelSpotifyDispatch()
        currentController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        cancelSpotifyDispatch()
        val ctrl = currentController ?: return
        val clamped = positionMs.coerceIn(0L, max(1L, _state.value.durationMs))
        ctrl.transportControls.seekTo(clamped)
        _state.value = _state.value.copy(
            basePositionMs = clamped,
            lastPositionUpdateElapsedMs = SystemClock.elapsedRealtime()
        )
    }

    fun skipToQueueItem(queueId: Long) {
        cancelSpotifyDispatch()
        val ctrl = currentController ?: return
        Log.i(TAG, "skipToQueueItem($queueId)")
        ctrl.transportControls.skipToQueueItem(queueId)
    }

    fun triggerCustomAction(slot: CustomActionSlot?): Boolean {
        val ctrl = currentController ?: return false
        val s = slot ?: return false
        Log.i(TAG, "sendCustomAction(${s.action}, ${s.name})")
        return runCatching {
            ctrl.transportControls.sendCustomAction(s.action, s.extras)
            true
        }.getOrDefault(false)
    }

    fun toggleLike(): Boolean = triggerCustomAction(_state.value.likeAction)
    fun toggleShuffle(): Boolean = triggerCustomAction(_state.value.shuffleAction)
    fun toggleRepeat(): Boolean = triggerCustomAction(_state.value.repeatAction)
    fun startRadio(): Boolean = triggerCustomAction(_state.value.radioAction)

    /**
     * Play a song directly on background Spotify WITHOUT leaving the spatial app!
     * Uses MediaController.TransportControls.playFromSearch which Spotify natively supports.
     */
    fun playInSpotifyBackground(
        title: String,
        artist: String = "",
        album: String = "",
        allowActivityFallback: Boolean = false,
    ): Boolean {
        val ctrl = findSpotifyController()
        val query = buildString {
            append(title.trim())
            if (artist.isNotBlank() && !title.contains(artist, ignoreCase = true)) {
                append(" ")
                append(artist.trim())
            }
        }.trim()
        if (query.isBlank()) return false

        if (ctrl != null) {
            val extras = Bundle().apply {
                putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
                putString(MediaStore.EXTRA_MEDIA_TITLE, title)
                if (artist.isNotBlank()) putString(MediaStore.EXTRA_MEDIA_ARTIST, artist)
                if (album.isNotBlank()) putString(MediaStore.EXTRA_MEDIA_ALBUM, album)
                putString("query", query)
            }
            Log.i(TAG, "playFromSearch")
            runCatching {
                ctrl.transportControls.playFromSearch(query, extras)
                _state.value = _state.value.copy(lastActionHint = "正在切换：$title")
                return true
            }.onFailure { e ->
                Log.w(TAG, "playFromSearch failed", e)
            }
        }

        if (!allowActivityFallback) return false

        // Fallback: if Spotify process isn't alive yet and caller allows one-time wakeup
        return runCatching {
            val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                setPackage("com.spotify.music")
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
                putExtra(MediaStore.EXTRA_MEDIA_TITLE, title)
                if (artist.isNotBlank()) putExtra(MediaStore.EXTRA_MEDIA_ARTIST, artist)
                putExtra("query", query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun playArtistOrPlaylistInSpotify(query: String, isArtist: Boolean = false): Boolean {
        val ctrl = findSpotifyController() ?: return false
        val extras = Bundle().apply {
            if (isArtist) {
                putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE)
                putString(MediaStore.EXTRA_MEDIA_ARTIST, query)
            } else {
                putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE)
            }
            putString("query", query)
        }
        Log.i(TAG, "playArtistOrPlaylist")
        return runCatching {
            ctrl.transportControls.playFromSearch(query, extras)
            _state.value = _state.value.copy(lastActionHint = "正在播放：$query")
            true
        }.getOrDefault(false)
    }

    fun hasSpotifySession(): Boolean = findSpotifyController() != null

    /**
     * Silently wakes Spotify's background audio service via explicit ACTION_MEDIA_BUTTON
     * directed strictly at com.spotify.music's MediaButtonReceiver — ZERO 2D Activity popup!
     */
    fun wakeSpotifyInBackgroundSilently(): Boolean {
        val pm = appContext.packageManager
        val probeIntent = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage("com.spotify.music")
        val receivers = runCatching { pm.queryBroadcastReceivers(probeIntent, 0) }.getOrNull().orEmpty()
        val now = SystemClock.uptimeMillis()

        var sent = false
        for (ri in receivers) {
            val act = ri.activityInfo ?: continue
            val comp = ComponentName(act.packageName, act.name)
            runCatching {
                val down = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    component = comp
                    addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
                }
                val up = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    component = comp
                    addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                    putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(now, now + 20, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
                }
                appContext.sendBroadcast(down)
                appContext.sendBroadcast(up)
                Log.i(TAG, "Sent silent ACTION_MEDIA_BUTTON(PLAY) to ${comp.flattenToShortString()}")
                sent = true
            }.onFailure { e ->
                Log.w(TAG, "Failed to send MEDIA_BUTTON to ${comp.flattenToShortString()}", e)
            }
        }
        // A global media key can resume an unrelated paused app. Keep the wakeup targeted.
        // Also ping Spotify MediaBrowserService to spin up its background process without UI
        connectSpotifyBrowser()
        return sent
    }

    /**
     * Plays a specific Spotify URI (track/playlist/album) purely in the background via active MediaController.
     * Checks PlaybackState action bitmask so unsupported calls never get silently swallowed.
     */
    fun playSpotifyUriSilently(uri: String, fallbackTitle: String = "", fallbackArtist: String = ""): Boolean {
        val ctrl = findSpotifyController() ?: return false
        val actionsMask = ctrl.playbackState?.actions ?: 0L
        val canPlayUri = (actionsMask and PlaybackState.ACTION_PLAY_FROM_URI) != 0L
        val canPlaySearch = (actionsMask and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L
        Log.i(TAG, "Spotify transport: uri=$canPlayUri search=$canPlaySearch")
        if (canPlayUri) {
            val ok = runCatching {
                ctrl.transportControls.playFromUri(Uri.parse(uri), null)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        if (canPlaySearch && fallbackTitle.isNotBlank()) {
            return playInSpotifyBackground(fallbackTitle, fallbackArtist)
        }
        return false
    }

    suspend fun playSpotifyUriAndReturn(uri: String): Boolean {
        Log.i(TAG, "playSpotifyUriAndReturn (last-resort wakeup)")
        val opened = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                setPackage("com.spotify.music")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            appContext.startActivity(viewIntent)
        }.isSuccess
        if (!opened) return false
        // Keep both returns at 550/1150 ms, tied to this request and its window lifetime.
        for (waitMs in listOf(550L, 600L)) {
            delay(waitMs)
            runCatching {
                val back = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                if (back != null) {
                    back.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                    appContext.startActivity(back)
                }
            }
        }
        return true
    }

    fun playSpotifyUri(uri: String): Boolean {
        val ctrl = findSpotifyController() ?: return false
        Log.i(TAG, "playFromUri")
        return runCatching {
            ctrl.transportControls.playFromUri(Uri.parse(uri), null)
            true
        }.getOrDefault(false)
    }

    fun playBrowserMediaId(mediaId: String): Boolean {
        val ctrl = findSpotifyController() ?: return false
        Log.i(TAG, "playFromMediaId")
        return runCatching {
            ctrl.transportControls.playFromMediaId(mediaId, null)
            true
        }.getOrDefault(false)
    }

    internal fun paletteForDisplay(bitmap: Bitmap): AmbientPalette {
        if (bitmap.isRecycled) return AmbientPalette()
        val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
            runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return AmbientPalette()
        } else bitmap
        return try {
            runCatching { extractAmbientPalette(readable) }.getOrElse { AmbientPalette() }
        } finally {
            if (readable !== bitmap) readable.recycle()
        }
    }

    fun setVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * maxVol).toInt().coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        _state.value = _state.value.copy(volumeFraction = target.toFloat() / maxVol.toFloat())
    }

    fun syncVolume() {
        val current = readVolumeFraction()
        if (abs(current - _state.value.volumeFraction) > 0.01f) {
            _state.value = _state.value.copy(volumeFraction = current)
        }
    }

    fun refreshInteractiveState(): Boolean {
        val interactive = runCatching { powerManager.isInteractive }.getOrDefault(true)
        if (_isInteractive.value != interactive) {
            _isInteractive.value = interactive
            if (interactive) syncVolume()
        }
        return interactive
    }

    fun isPackageInstalled(packageName: String): Boolean =
        runCatching { appContext.packageManager.getLaunchIntentForPackage(packageName) != null }
            .getOrDefault(false)

    /**
     * If `packageName` already has an active MediaSession, takes control of it immediately;
     * otherwise launches the app so the user can start playback and return to Aura.
     * Returns true if an active session was attached right away.
     */
    fun openOrControl(packageName: String): Boolean {
        selectSource(packageName)
        refreshSessions()
        if (currentController?.packageName == packageName) return true
        openSourceApp(packageName)
        return false
    }

    fun openSourceApp(packageName: String = _state.value.packageName.ifBlank { "com.spotify.music" }) {
        val pm = appContext.packageManager
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
    }

    fun openNotificationListenerSettings(): Boolean {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listenerComponent.flattenToString())
        return listOf(detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)).any { intent ->
            runCatching { appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
    }

    // --- Spotify MediaBrowser probe & library navigation ---

    fun connectSpotifyBrowser() {
        mainHandler.post {
            if (!sessionsRegistered) return@post
            disconnectSpotifyBrowser()
            _browserState.value = _browserState.value.copy(status = "connecting")
            tryConnectBrowserService(
                ComponentName(
                    "com.spotify.music",
                    "com.spotify.mediabrowserservice.mediabrowserservice.SpotifyMediaBrowserService"
                ),
                allowFallback = true
            )
        }
    }

    private fun tryConnectBrowserService(component: ComponentName, allowFallback: Boolean) {
        val callback = object : MediaBrowser.ConnectionCallback() {
            override fun onConnected() {
                val browser = spotifyBrowser ?: return
                val root = runCatching { browser.root }.getOrNull().orEmpty()
                Log.i(TAG, "SpotifyBrowser CONNECTED (${component.shortClassName})")
                if (root.isBlank()) {
                    _browserState.value = SpotifyBrowserState(status = "rejected")
                    return
                }
                _browserState.value = SpotifyBrowserState(
                    status = "connected",
                    rootId = root,
                    currentParentId = root,
                    breadcrumb = listOf(root to "Spotify 音乐库")
                )
                subscribeBrowserNode(root)
            }

            override fun onConnectionFailed() {
                Log.w(TAG, "SpotifyBrowser FAILED (${component.shortClassName})")
                if (allowFallback) {
                    tryConnectBrowserService(
                        ComponentName(
                            "com.spotify.music",
                            "com.spotify.mediabrowserservice.medialibraryservice.SpotifyMediaLibraryService"
                        ),
                        allowFallback = false
                    )
                } else {
                    _browserState.value = SpotifyBrowserState(status = "rejected")
                }
            }

            override fun onConnectionSuspended() {
                Log.w(TAG, "SpotifyBrowser SUSPENDED")
            }
        }
        runCatching {
            val hints = Bundle().apply {
                putBoolean("android.service.media.extra.SUGGESTED", false)
            }
            val browser = MediaBrowser(appContext, component, callback, hints)
            spotifyBrowser = browser
            browser.connect()
        }.onFailure { e ->
            Log.w(TAG, "SpotifyBrowser connect exception", e)
            _browserState.value = SpotifyBrowserState(status = "rejected")
        }
    }

    fun openBrowserNode(mediaId: String, title: String) {
        val cur = _browserState.value
        val newCrumb = cur.breadcrumb + (mediaId to title)
        _browserState.value = cur.copy(currentParentId = mediaId, breadcrumb = newCrumb)
        subscribeBrowserNode(mediaId)
    }

    fun navigateBrowserUp() {
        val cur = _browserState.value
        if (cur.breadcrumb.size <= 1) return
        val nextCrumb = cur.breadcrumb.dropLast(1)
        val parentId = nextCrumb.last().first
        _browserState.value = cur.copy(currentParentId = parentId, breadcrumb = nextCrumb)
        subscribeBrowserNode(parentId)
    }

    private fun subscribeBrowserNode(parentId: String) {
        val browser = spotifyBrowser ?: return
        if (!browser.isConnected) return
        subscribedBrowserId?.let { old -> runCatching { browser.unsubscribe(old) } }
        subscribedBrowserId = parentId
        runCatching {
            browser.subscribe(parentId, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(
                    parentId: String,
                    children: MutableList<MediaBrowser.MediaItem>
                ) {
                    Log.i(TAG, "SpotifyBrowser children = ${children.size}")
                    val mapped = children.map { item ->
                        val desc = item.description
                        BrowserMediaItem(
                            mediaId = item.mediaId ?: desc.mediaId.orEmpty(),
                            title = desc.title?.toString().orEmpty(),
                            subtitle = desc.subtitle?.toString().orEmpty(),
                            iconUri = desc.iconUri?.toString(),
                            iconBitmap = desc.iconBitmap,
                            isBrowsable = item.isBrowsable,
                            isPlayable = item.isPlayable
                        )
                    }
                    _browserState.value = _browserState.value.copy(items = mapped)
                }

                override fun onError(parentId: String) {
                    Log.w(TAG, "SpotifyBrowser subscribe error")
                }
            })
        }
    }

    private fun disconnectSpotifyBrowser() {
        runCatching { spotifyBrowser?.disconnect() }
        spotifyBrowser = null
        subscribedBrowserId = null
    }

    private fun findSpotifyController(): MediaController? {
        return activeControllers.firstOrNull { it.packageName == "com.spotify.music" }
    }

    private fun updateControllers(controllers: List<MediaController>) {
        activeControllers = controllers
        val chosen = pickBestController(controllers)
        if (chosen?.sessionToken != currentController?.sessionToken) {
            detachController()
            currentController = chosen
            chosen?.registerCallback(controllerCallback)
        }
        publishCurrentController()
    }

    private fun pickBestController(controllers: List<MediaController>): MediaController? {
        if (controllers.isEmpty()) return null
        // Explicit selection remains authoritative even during a session gap.
        preferredPackage?.let { pkg ->
            return controllers.firstOrNull { it.packageName==pkg && it.playbackState?.state==PlaybackState.STATE_PLAYING }
                ?: controllers.firstOrNull { it.packageName==pkg }
        }
        controllers.firstOrNull {
            supportedPlayer(it.packageName) && it.playbackState?.state==PlaybackState.STATE_PLAYING
        }?.let { return it }
        controllers.firstOrNull { it.playbackState?.state==PlaybackState.STATE_PLAYING }?.let { return it }
        return controllers.firstOrNull { it.packageName == "com.spotify.music" }
            ?: controllers.firstOrNull()
    }

    private fun detachController() {
        runCatching { currentController?.unregisterCallback(controllerCallback) }
        currentController = null
    }

    private fun publishCurrentController() {
        if (!sessionsRegistered) return
        val sources = activeControllers
            .distinctBy { it.packageName }
            .map {
                MediaSourceInfo(
                    packageName = it.packageName,
                    displayName = friendlySourceName(it.packageName),
                    isPlaying = it.playbackState?.state == PlaybackState.STATE_PLAYING
                )
            }

        val ctrl = currentController
        if (ctrl == null) {
            _state.value = NowPlayingState(
                hasListenerPermission = true,
                hasActiveSession = false,
                packageName = preferredPackage.orEmpty(),
                sourceName = preferredPackage?.let { friendlySourceName(it) } ?: "Spotify",
                availableSources = sources,
                volumeFraction = readVolumeFraction()
            )
            return
        }

        val meta = ctrl.metadata
        val pb = ctrl.playbackState

        val mediaId = meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty()
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val metadataArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // Hardware bitmaps cannot be sampled by the palette extractor.
        val art = metadataArt?.takeUnless { it.isRecycled }?.let { image ->
            if (image.config == Bitmap.Config.HARDWARE)
                runCatching { image.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            else image
        }
        val artUri = normalizeMediaArtUrl(
            meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        )

        val palette = if (art != null) {
            val key = SessionArtwork(ctrl.packageName, mediaId, title, artist, album,
                metadataArt?.generationId ?: art.generationId)
            if (key != lastArtwork) {
                cachedPalette = paletteForDisplay(art)
                lastArtwork = key
            }
            cachedPalette
        } else {
            defaultPaletteForPackage(ctrl.packageName)
        }

        val activeQueueId = pb?.activeQueueItemId ?: -1L
        val rawQueue = runCatching { ctrl.queue }.getOrNull().orEmpty()
        val queueTracks = rawQueue.mapNotNull { qi ->
            val d = qi.description ?: return@mapNotNull null
            val qTitle = d.title?.toString()?.trim().orEmpty()
            if (qTitle.isBlank()) return@mapNotNull null
            QueueTrack(
                queueId = qi.queueId,
                title = qTitle,
                subtitle = d.subtitle?.toString()?.trim().orEmpty(),
                mediaId = d.mediaId.orEmpty(),
                artwork = d.iconBitmap,
                artworkUri = normalizeMediaArtUrl(d.iconUri?.toString()),
                isActive = qi.queueId == activeQueueId
            )
        }

        // Parse Spotify / MediaSession custom actions (Like, Shuffle, Repeat, Radio)
        var likeSlot: CustomActionSlot? = null
        var isLiked = false
        var shuffleSlot: CustomActionSlot? = null
        var isShuffleActive = false
        var repeatSlot: CustomActionSlot? = null
        var repeatLabel = ""
        var repeatMode = 0
        var radioSlot: CustomActionSlot? = null

        pb?.customActions?.forEach { ca ->
            val act = ca.action.orEmpty()
            val name = ca.name?.toString().orEmpty()
            val low = "${act.lowercase()} ${name.lowercase()}"
            val slot = CustomActionSlot(act, name, ca.extras)
            when {
                low.contains("collection") || low.contains("favorite") || low.contains("like") ||
                    name.contains("收藏") || name.contains("喜欢") -> {
                    likeSlot = slot
                    isLiked = low.contains("remove") || name.contains("删除") || name.contains("取消")
                }
                low.contains("shuffle") || name.contains("随机") -> {
                    shuffleSlot = slot
                    isShuffleActive = low.contains("disable") || name.contains("关闭") || name.contains("取消随机")
                }
                low.contains("repeat") || name.contains("循环") -> {
                    repeatSlot = slot
                    repeatLabel = name
                    // Spotify custom action names describe the NEXT action or current mode:
                    // "开始单曲循环" -> currently repeat-all; "关闭循环"/"取消循环" -> currently repeat-one;
                    // "开启循环"/"开始循环" -> currently off.
                    repeatMode = when {
                        low.contains("repeat_off") || name.contains("关闭循环") || name.contains("取消循环") || name.contains("关闭单曲") -> 2
                        low.contains("repeat_one") || name.contains("开始单曲") || name.contains("单曲循环") -> 1
                        low.contains("disable") -> 1
                        else -> 0
                    }
                }
                low.contains("radio") || name.contains("电台") -> {
                    radioSlot = slot
                }
            }
        }

        val actionsMask = pb?.actions ?: 0L
        val supportsSearch = (actionsMask and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L

        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING
        val basePos = pb?.position ?: 0L
        val lastUpd = pb?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime()
        val speed = pb?.playbackSpeed?.takeIf { it > 0f } ?: 1f

        val prev = _state.value
        val sameTrack = prev.packageName == ctrl.packageName && prev.mediaId == mediaId &&
            prev.album == album && prev.title == title && prev.artist == artist

        _state.value = NowPlayingState(
            hasListenerPermission = true,
            hasActiveSession = true,
            packageName = ctrl.packageName,
            sourceName = friendlySourceName(ctrl.packageName),
            mediaId = mediaId,
            title = title.ifBlank { "等待播放曲目" },
            artist = artist.ifBlank { friendlySourceName(ctrl.packageName) },
            album = album,
            artwork = art,
            highResArtworkUrl = artUri,
            palette = palette,
            isPlaying = isPlaying,
            durationMs = max(0L, duration),
            recordingYear = meta?.getLong(MediaMetadata.METADATA_KEY_YEAR)?.takeIf { it in 1000L..9999L }?.toInt()
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DATE)?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1000..9999 },
            basePositionMs = max(0L, basePos),
            lastPositionUpdateElapsedMs = lastUpd,
            playbackSpeed = speed,
            volumeFraction = readVolumeFraction(),
            availableSources = sources,
            queue = queueTracks,
            activeQueueItemId = activeQueueId,
            isLiked = isLiked,
            likeAction = likeSlot,
            shuffleAction = shuffleSlot,
            isShuffleActive = isShuffleActive,
            repeatAction = repeatSlot,
            repeatLabel = repeatLabel,
            repeatMode = repeatMode,
            radioAction = radioSlot,
            supportsPlayFromSearch = supportsSearch,
            lastActionHint = if (sameTrack) prev.lastActionHint else ""
        )
    }

    /**
     * Converts Spotify's restricted content://com.spotify.mobile.android.mediaapi/spotify%3Aimage%3A{hash}
     * URIs directly into public high-resolution https://i.scdn.co/image/{hash} CDN URLs!
     */
    private fun normalizeMediaArtUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        if (raw.startsWith("https://")) return raw
        if (raw.startsWith("http://")) return "https://${raw.removePrefix("http://")}"
        val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
        val marker = "spotify:image:"
        val idx = decoded.indexOf(marker)
        if (idx >= 0) {
            val hash = decoded.substring(idx + marker.length)
                .substringBefore("?")
                .substringBefore("/")
                .trim()
            if (hash.length >= 16) {
                return "https://i.scdn.co/image/$hash"
            }
        }
        return null
    }

    private fun readVolumeFraction(): Float {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        return cur.toFloat() / maxVol.toFloat()
    }

    private fun isNotificationListenerEnabled(): Boolean {
        return runCatching {
            appContext.getSystemService(android.app.NotificationManager::class.java)
                ?.isNotificationListenerAccessGranted(listenerComponent) == true
        }.getOrDefault(false)
    }

    private fun friendlySourceName(pkg: String): String = when {
        pkg.contains("spotify", ignoreCase = true) -> "Spotify"
        pkg.contains("apple.android.music", ignoreCase = true) -> "Apple Music"
        pkg.contains("youtube", ignoreCase = true) -> "YouTube"
        pkg.contains("luna.music", ignoreCase = true) -> "汽水音乐"
        pkg.contains("netease", ignoreCase = true) -> "网易云音乐"
        pkg.contains("qqmusic", ignoreCase = true) -> "QQ 音乐"
        else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun defaultPaletteForPackage(pkg: String): AmbientPalette = when {
        pkg.contains("spotify", ignoreCase = true) ->
            AmbientPalette(
                primary = Color(0xFF1DB954),
                secondary = Color(0xFF0F766E),
                tertiary = Color(0xFF38BDF8),
                accent = Color(0xFF86EFAC),
                deepBase = Color(0xFF071A14)
            )
        pkg.contains("luna.music", ignoreCase = true) ->
            AmbientPalette(
                primary = Color(0xFF06B6D4),
                secondary = Color(0xFF0284C7),
                tertiary = Color(0xFF34D399),
                accent = Color(0xFF67E8F9),
                deepBase = Color(0xFF071920)
            )
        else ->
            AmbientPalette(
                primary = Color(0xFF6366F1),
                secondary = Color(0xFF0EA5E9),
                tertiary = Color(0xFFEC4899),
                accent = Color(0xFFC4B5FD),
                deepBase = Color(0xFF0B1022)
            )
    }

    /**
     * Apple Music inspired 4-color + deep-base adaptive mesh palette extractor.
     */
    private fun extractAmbientPalette(bitmap: Bitmap): AmbientPalette {
        val scaled = runCatching {
            Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        }.getOrNull() ?: return AmbientPalette()

        val hsv = FloatArray(3)
        val hueBuckets = FloatArray(12)
        val bucketSat = FloatArray(12)
        val bucketVal = FloatArray(12)
        val bucketCount = IntArray(12)

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val pixel = scaled.getPixel(x, y)
                if (AndroidColor.alpha(pixel) < 200) continue
                AndroidColor.colorToHSV(pixel, hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (v < 0.12f || v > 0.97f) continue
                val bucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                val weight = (0.30f + s * 1.65f) * (1f - abs(v - 0.60f) * 0.85f)
                hueBuckets[bucket] += weight
                bucketSat[bucket] += s * weight
                bucketVal[bucket] += v * weight
                bucketCount[bucket]++
            }
        }
        if (scaled != bitmap) scaled.recycle()

        fun bucketToHsv(idx: Int, minS: Float, maxS: Float, minV: Float, maxV: Float): FloatArray {
            val w = hueBuckets[idx].coerceAtLeast(0.001f)
            return floatArrayOf(
                idx * 30f + 15f,
                (bucketSat[idx] / w).coerceIn(minS, maxS),
                (bucketVal[idx] / w).coerceIn(minV, maxV)
            )
        }

        val sorted = (0 until 12)
            .filter { bucketCount[it] > 0 }
            .sortedByDescending { hueBuckets[it] }

        val pHsv = if (sorted.isNotEmpty()) {
            bucketToHsv(sorted[0], 0.42f, 0.88f, 0.56f, 0.90f)
        } else {
            floatArrayOf(225f, 0.62f, 0.72f)
        }

        val secIdx = sorted.drop(1).maxByOrNull { idx ->
            val dist = min(abs(idx - sorted[0]), 12 - abs(idx - sorted[0]))
            hueBuckets[idx] * (0.6f + dist * 0.22f)
        }
        val sHsv = if (secIdx != null) {
            bucketToHsv(secIdx, 0.36f, 0.84f, 0.44f, 0.82f)
        } else {
            floatArrayOf((pHsv[0] + 45f) % 360f, (pHsv[1] * 0.88f).coerceIn(0.35f, 0.82f), 0.64f)
        }

        val tertIdx = sorted.firstOrNull { it != sorted.firstOrNull() && it != secIdx }
        val tHsv = if (tertIdx != null) {
            bucketToHsv(tertIdx, 0.38f, 0.85f, 0.48f, 0.84f)
        } else {
            floatArrayOf((pHsv[0] + 310f) % 360f, (pHsv[1] * 0.78f).coerceIn(0.32f, 0.78f), 0.62f)
        }

        val accentHsv = floatArrayOf(
            pHsv[0],
            (pHsv[1] * 0.52f).coerceIn(0.22f, 0.56f),
            min(0.98f, pHsv[2] + 0.22f)
        )
        val deepHsv = floatArrayOf(
            pHsv[0],
            (pHsv[1] * 0.65f).coerceIn(0.25f, 0.58f),
            0.14f
        )

        return AmbientPalette(
            primary = Color(AndroidColor.HSVToColor(pHsv)),
            secondary = Color(AndroidColor.HSVToColor(sHsv)),
            tertiary = Color(AndroidColor.HSVToColor(tHsv)),
            accent = Color(AndroidColor.HSVToColor(accentHsv)),
            deepBase = Color(AndroidColor.HSVToColor(deepHsv))
        )
    }
}
