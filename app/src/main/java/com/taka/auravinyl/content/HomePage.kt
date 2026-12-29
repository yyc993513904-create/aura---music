package com.taka.auravinyl.content

import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.SearchField
import com.pico.spatial.ui.design.SearchFieldDefaults
import com.pico.spatial.ui.design.Slider
import com.pico.spatial.ui.design.SliderDefaults
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.windows.TabBar
import com.pico.spatial.ui.design.windows.Toolbar
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.spatial.ui.foundation.hover.disableSpatialHoverEffect
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.taka.auravinyl.data.AudioEnergySnapshot
import com.taka.auravinyl.data.BilibiliAccountState
import com.taka.auravinyl.data.BilibiliAuthManager
import com.taka.auravinyl.data.CatalogTrack
import com.taka.auravinyl.data.LocalFolderPickerBridge
import com.taka.auravinyl.data.LocalMusicRepository
import com.taka.auravinyl.data.LocalMusicState
import com.taka.auravinyl.data.LyricsPayload
import com.taka.auravinyl.data.MusicCatalogRepository
import com.taka.auravinyl.data.MusicVideoItem
import com.taka.auravinyl.data.RemoteImageCache
import com.taka.auravinyl.data.ResolvedVideoStream
import com.taka.auravinyl.data.SourcePolicy
import com.taka.auravinyl.data.SpatialNowPlayingSnapshot
import com.taka.auravinyl.data.SpatialPlaybackStateBus
import com.taka.auravinyl.data.SpotifyAccountState
import com.taka.auravinyl.data.SpotifyApiClient
import com.taka.auravinyl.data.SpotifyConnectResult
import com.taka.auravinyl.data.SpotifyCuratedPlaylist
import com.taka.auravinyl.data.SpotifyPlaylistDetail
import com.taka.auravinyl.data.SpotifyUserPlaylist
import com.taka.auravinyl.data.rememberRemoteBitmap
import com.taka.auravinyl.data.rememberTrackArtworkBitmap
import com.taka.auravinyl.media.AmbientPalette
import com.taka.auravinyl.media.AmbientScene
import com.taka.auravinyl.media.AmbientSoundscapeEngine
import com.taka.auravinyl.media.AmbientSoundscapeState
import com.taka.auravinyl.media.DirectPlayerState
import com.taka.auravinyl.media.MediaBridge
import com.taka.auravinyl.media.NowPlayingState
import com.taka.auravinyl.media.QueueTrack
import com.taka.auravinyl.media.SpatialAudioEngine
import com.taka.auravinyl.media.SpatialSoundstageMode
import com.taka.auravinyl.media.SystemAudioVisualizerBridge
import com.taka.auravinyl.platform.DebugBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private const val TAB_NOW_PLAYING = 0
private const val TAB_SEARCH = 1
private const val TAB_LIBRARY = 2
private const val TAB_VIDEO = 3

/**
 * Process-scoped window mode state so PICO OS 6 dynamic window resizes
 * (1180x660dp <-> 340x340dp Mini Cover) NEVER reset isMiniMode or activeTab
 * even if the Activity or Compose host recreates on configuration change.
 */
private object AuraWindowSessionState {
    val activeTabState = mutableIntStateOf(TAB_NOW_PLAYING)
    val isMiniModeState = mutableStateOf(false)
    val enteredImmersiveFromMiniState = mutableStateOf(false)
    val restoringFullWindowState = mutableStateOf(false)
    val motionCoverEnabledState = mutableStateOf(false)
    val bilingualEnabledState = mutableStateOf(true)
}

private data class LyricTrack(
    val title:String, val artist:String, val album:String, val durationMs:Long,
    val source:String, val bundled:Boolean, val id:String
) {
    // A notification can fill in artist, album and duration after playback
    // begins. Prefer its recording ID. Keep the title for players that reuse IDs.
    val key = if (id.isNotBlank()) {
        listOf(source, "id", id.trim(), title.trim())
    } else {
        val seconds = if (durationMs > 0L) (durationMs + 500L) / 1000L else 0L
        listOf(source, "tags", title.trim(), artist.trim(), album.trim(), seconds.toString())
    }.joinToString("\u0000")
}

private fun stageTrack(local:DirectPlayerState, media:NowPlayingState):LyricTrack?{
    if(local.isActive){
        val song=local.currentTrack ?: return null
        return LyricTrack(song.title,song.artist,song.album,local.durationMs,"D:"+song.source,
            song.source=="Bundled",song.id)
    }
    if(!media.hasListenerPermission || !media.hasActiveSession ||
        media.title.isBlank() || media.title=="等待播放曲目") return null
    return LyricTrack(media.title,media.artist,media.album,media.durationMs,media.packageName,false,media.mediaId)
}

// Read the current session again on entry/exit. A minimized player's
// composition may still be displaying metadata from a previous track.
private fun currentCover(local:DirectPlayerState, remote:NowPlayingState): TideSession.Cover? {
    if (local.isActive) {
        val t=local.currentTrack ?: return null
        return TideSession.Cover(listOf("local",t.id,t.title,t.artist).joinToString("\u0000"),local.artwork)
    }
    if(!remote.hasActiveSession || !remote.hasListenerPermission || !supportedPlayer(remote.packageName) ||
        (remote.mediaId.isBlank() && (remote.title.isBlank() || remote.title=="等待播放曲目")))return null
    // Cover provenance is stricter than a new-song event. A second record
    // with no media ID should not borrow the first jacket or reset the music.
    val fields=if(remote.mediaId.isNotBlank())listOf(remote.packageName,remote.mediaId,remote.title)
        else listOf(remote.packageName,"",remote.title,remote.artist,remote.album)
    return TideSession.Cover(fields.joinToString("\u0000"),remote.artwork)
}

private sealed class OpenedCollection {
    data object LikedSongs : OpenedCollection()
    data object LocalFolder : OpenedCollection()
    data object BundledDemo : OpenedCollection()
    data class UserPlaylist(val playlist: SpotifyUserPlaylist) : OpenedCollection()
    data class CuratedPlaylist(val playlist: SpotifyCuratedPlaylist) : OpenedCollection()
}

@Composable
fun WindowContainerScope.HomePage() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val mediaBridge = remember { MediaBridge(context.applicationContext) }
    val mediaState by mediaBridge.state.collectAsState()
    val isInteractive by mediaBridge.isInteractive.collectAsState()
    val spotifyAccount by SpotifyApiClient.state.collectAsState()
    val biliAccount by BilibiliAuthManager.state.collectAsState()
    val localMusic by LocalMusicRepository.state.collectAsState()

    val previewNotifiedIds = remember { mutableSetOf<String>() }

    val directEngine = remember {
        SpatialAudioEngine(
            appContext = context.applicationContext,
            scope = scope,
            onRequestPauseExternal = { mediaBridge.pauseIfPlaying() }
        )
    }
    val directState by directEngine.state.collectAsState()

    var activeTab by AuraWindowSessionState.activeTabState
    var nowPlayingRightPanel by remember { mutableIntStateOf(0) } // 0 = Lyrics, 1 = Queue
    var toastText by remember { mutableStateOf("") }

    // Apple Vision Pro style silent Mini Cover Window Mode (persists across PICO resize config changes!)
    var isMiniMode by AuraWindowSessionState.isMiniModeState
    var enteredImmersiveFromMini by AuraWindowSessionState.enteredImmersiveFromMiniState
    var restoringFullWindow by AuraWindowSessionState.restoringFullWindowState
    var miniShowOverlay by remember { mutableStateOf(false) }

    // Bilibili Account QR Login Dialog, Spotify BYOK & Spatial Soundstage/Focus Sanctuary modal
    var showBiliDialog by remember { mutableStateOf(false) }
    var showSpotifyByokDialog by remember { mutableStateOf(false) }
    var showSoundSanctuaryDialog by remember { mutableStateOf(false) }
    var preferredMvQn by remember { mutableIntStateOf(120) }

    // Shared Space multi-window & ambient focus state (30Hz audioEnergy is collected ONLY inside leaf visualizers!)
    val spatialNavigator = LocalSpatialNavigator.current
    val tide = rememberTide(){ toastText=it }
    val lockWindow = tide.target || tide.visible
    val season = remember(tide) { SeasonLaunch(context.applicationContext, tide, mediaBridge, directEngine, scope) }
    DisposableEffect(season) { onDispose { season.cancel() } }
    LaunchedEffect(mediaState.packageName, mediaState.isPlaying, mediaState.hasActiveSession, directState.isActive) {
        if (!directState.isActive && mediaState.isPlaying && mediaState.hasActiveSession &&
            mediaBridge.localSession(mediaState.packageName)) season.played(mediaState.packageName)
    }
    LaunchedEffect(activeTab, isMiniMode, lockWindow, showSoundSanctuaryDialog, showSpotifyByokDialog, showBiliDialog) {
        if (activeTab != TAB_NOW_PLAYING || isMiniMode || lockWindow ||
            showSoundSanctuaryDialog || showSpotifyByokDialog || showBiliDialog) season.cancel()
    }
    val isFloatingLyricsOpen by SpatialPlaybackStateBus.isFloatingLyricsOpen.collectAsState()
    val isCinemaDimmed by SpatialPlaybackStateBus.isCinemaDimmed.collectAsState()
    val lightfieldIntensity by SpatialPlaybackStateBus.lightfieldIntensity.collectAsState()
    val showImmersiveLyrics by SpatialPlaybackStateBus.showImmersiveLyrics.collectAsState()
    val ambientState by AmbientSoundscapeEngine.state.collectAsState()
    val isSpotifyInstalled = remember(context) {
        runCatching { context.packageManager.getPackageInfo("com.spotify.music", 0); true }.getOrDefault(false)
    }

    // Motion Canvas cover art & Bilingual lyrics toggles
    var motionCoverEnabled by AuraWindowSessionState.motionCoverEnabledState
    var bilingualEnabled by AuraWindowSessionState.bilingualEnabledState

    // High-res upgraded artwork & lyrics for active track
    var highResArtwork by remember { mutableStateOf<Bitmap?>(null) }
    var lyricsPayload by remember { mutableStateOf<LyricsPayload?>(null) }
    var isLoadingLyrics by remember { mutableStateOf(false) }

    // Live playback position ticker
    var livePositionMs by remember { mutableLongStateOf(0L) }
    var isDraggingSeek by remember { mutableStateOf(false) }
    var dragSeekFraction by remember { mutableFloatStateOf(0f) }

    // Search & curated discovery channels (-1: 我的常听, 0:华语, 1:欧美, 2:日系, 3:游戏)
    var searchInput by remember { mutableStateOf("") }
    var submittedSearch by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<CatalogTrack>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var discoveryChannel by remember { mutableIntStateOf(0) }
    var userTouchedChannel by remember { mutableStateOf(false) }
    val channelTracks = remember { mutableStateMapOf<Int, List<CatalogTrack>>() }
    var isLoadingChannel by remember { mutableStateOf(false) }
    var recentSearches by remember { mutableStateOf(MusicCatalogRepository.getRecentSearches(context)) }

    // Official & personal Spotify playlists cache & drill-down
    val playlistDetails = remember { mutableStateMapOf<String, SpotifyPlaylistDetail>() }
    val userPlaylistTracks = remember { mutableStateMapOf<String, List<CatalogTrack>>() }
    var isLoadingUserPlaylistTracks by remember { mutableStateOf(false) }
    var isLoadingMoreCollection by remember { mutableStateOf(false) }
    var openedCollection by remember { mutableStateOf<OpenedCollection?>(null) }

    // True Spotify Web API liked-track status override (eliminates fake like feedback)
    var webApiLiked by remember { mutableStateOf<Boolean?>(null) }

    // Video / MV Cinema state
    var mvSearchInput by remember { mutableStateOf("") }
    var mvItems by remember { mutableStateOf<List<MusicVideoItem>>(emptyList()) }
    var mvRequest by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var isLoadingMvList by remember { mutableStateOf(false) }
    var selectedMv by remember { mutableStateOf<MusicVideoItem?>(null) }
    var activeVideoStream by remember { mutableStateOf<ResolvedVideoStream?>(null) }
    var isResolvingStream by remember { mutableStateOf(false) }
    var mvError by remember { mutableStateOf<String?>(null) }
    var isMvFullscreen by remember { mutableStateOf(false) }
    var mvLivePositionMs by remember { mutableLongStateOf(0L) }
    var mvInitialSeekMs by remember { mutableLongStateOf(0L) }
    var lastMvMatchedTrackKey by remember { mutableStateOf("") }

    val isDirectMode = directState.isActive
    val activeTitle = if (isDirectMode) directState.currentTrack?.title.orEmpty() else mediaState.title
    val activeArtist = if (isDirectMode) directState.currentTrack?.artist.orEmpty() else mediaState.artist
    val activeAlbum = if (isDirectMode) directState.currentTrack?.album.orEmpty() else mediaState.album
    val activeDurationMs = if (isDirectMode) directState.durationMs else mediaState.durationMs
    val activeIsPlaying = if (isDirectMode) directState.isPlaying else mediaState.isPlaying
    val activeTrackKey = stageTrack(directState,mediaState)?.key.orEmpty()
    val catalogTrackKey = "${if (isDirectMode) "D" else mediaState.packageName}|${activeTitle.trim()}|${activeArtist.trim()}"
    val currentLyrics = lyricsPayload?.takeIf { it.trackKey == activeTrackKey }

    val externalCoverFor = bindPlayerCover(tide, directEngine, mediaBridge)
    val externalCover = externalCoverFor(mediaState)
    val coverKey = currentCover(directState,mediaState)?.key.orEmpty()
    DisposableEffect(tide,directEngine,mediaBridge,externalCoverFor){
        tide.coverProvider = {
            val local = directEngine.state.value
            val remote = mediaBridge.state.value
            val cover = currentCover(local,remote)
            if (cover == null || local.isActive || cover.poster != null) cover
            else cover.copy(poster = externalCoverFor(remote))
        }
        tide.remainingMs = {
            val direct=directEngine.state.value
            val media=mediaBridge.state.value
            val duration=if(direct.isActive)direct.durationMs else media.durationMs
            val at=if(direct.isActive)direct.positionMs else media.currentPositionMs()
            if(duration<=0L || at<0L) -1L else (duration-at).coerceAtLeast(0L)
        }
        onDispose { tide.coverProvider=null;tide.remainingMs=null }
    }

    fun showToast(msg: String) {
        toastText = msg
    }

    // One owner for search, item selection, resolution and quality changes.
    // A late response to a previous intent may never start a different video.
    fun stopMvRequest() {
        mvRequest?.cancel()
        mvRequest = null
        isLoadingMvList = false
        isResolvingStream = false
        activeVideoStream = null
        mvError = null
    }

    fun openMvForQuery(query: String, matchedKey: String = "") {
        val clean = query.trim()
        activeTab = TAB_VIDEO
        stopMvRequest()
        mvSearchInput = clean
        lastMvMatchedTrackKey = matchedKey
        selectedMv = null
        mvItems = emptyList()
        mvInitialSeekMs = 0L
        mvLivePositionMs = 0L
        if (clean.isBlank()) {
            showToast("请先输入歌名或歌手")
            return
        }
        if (SourcePolicy.bilibiliMvEnabled) BilibiliAuthManager.init(context)
        isLoadingMvList = true
        mvRequest = scope.launch {
            val list = try {
                MusicCatalogRepository.searchMusicVideos(clean)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            currentCoroutineContext().ensureActive()
            if (activeTab != TAB_VIDEO) return@launch
            mvItems = list
            isLoadingMvList = false
            // Wait for an explicit choice. The first match may be a cover or live version.
            if (list.isEmpty()) mvError = "没有可用的 MV，请检查网络或换个关键词"
        }
    }

    fun selectAndPlayMv(item: MusicVideoItem, qn: Int = preferredMvQn, preservePosition: Boolean = false) {
        if (activeTab != TAB_VIDEO || mvItems.none { it.id == item.id }) return
        val sameItem = selectedMv?.id == item.id
        val resumeAt = if (preservePosition && sameItem) mvLivePositionMs else 0L
        stopMvRequest()
        selectedMv = item
        preferredMvQn = qn
        mvInitialSeekMs = resumeAt
        if (!preservePosition || !sameItem) mvLivePositionMs = 0L
        isResolvingStream = true
        mvRequest = scope.launch {
            val stream = try {
                MusicCatalogRepository.resolveVideoStream(item, preferredQn = qn)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            currentCoroutineContext().ensureActive()
            if (activeTab != TAB_VIDEO || selectedMv?.id != item.id) return@launch
            isResolvingStream = false
            activeVideoStream = stream
            if (stream == null) mvError = "该视频暂时无法播放，请重试或选择其他版本"
        }
    }

    fun performTrackSearch(query: String) {
        val clean = query.trim()
        searchInput = clean
        submittedSearch = clean
        if (clean.isBlank()) {
            searchResults = emptyList()
            return
        }
        MusicCatalogRepository.addRecentSearch(context, clean)
        recentSearches = MusicCatalogRepository.getRecentSearches(context)
        scope.launch {
            isSearching = true
            val spotifyHits = if (spotifyAccount.isConnected) {
                SpotifyApiClient.searchTracks(context, clean)
            } else emptyList()
            searchResults = if (spotifyHits.isNotEmpty()) spotifyHits else MusicCatalogRepository.searchTracks(clean)
            isSearching = false
        }
    }

    /**
     * Zero-popup background playback chain for any Spotify track/playlist:
     * 1. Spotify Connect Web API directly (0 popup, instant lossless switch on background Spotify)
     * 2. If Spotify is sleeping / not yet registered on Connect: silently wake SpotifyService in
     *    background via a Spotify-only ACTION_MEDIA_BUTTON (ZERO 2D Activity window!)
     *    and poll Spotify Connect until the background headset device registers (~1-3s), then switch!
     * 3. Last resort only if Spotify was force-stopped by OS or user is not logged in to Spotify API.
     */
    suspend fun dispatchSpotifySilently(
        trackUris: List<String> = emptyList(),
        contextUri: String? = null,
        offsetUri: String? = null,
        fallbackUri: String,
        title: String,
        artist: String = "",
    ) {
        if (spotifyAccount.isConnected) {
            // Level 1: Direct Spotify Connect (works with ZERO Spotify window open!)
            val res = SpotifyApiClient.playViaConnect(
                context = context,
                trackUris = if (contextUri.isNullOrBlank()) trackUris else emptyList(),
                contextUri = contextUri,
                offsetUri = if (!contextUri.isNullOrBlank()) offsetUri else null
            )
            currentCoroutineContext().ensureActive()
            if (res == SpotifyConnectResult.Success) {
                return
            }

            // Level 2: Silently wake background SpotifyService (NO 2D window!) & wait for Connect device
            if (res == SpotifyConnectResult.NoActiveDevice) {
                mediaBridge.refreshSessions()
                val hadSession = mediaBridge.hasSpotifySession()
                if (hadSession) {
                    mediaBridge.resumeSpotifyPlayback()
                } else {
                    mediaBridge.wakeSpotifyInBackgroundSilently()
                }
                for (attempt in 0 until 6) {
                    delay(400L)
                    mediaBridge.refreshSessions()
                    val retryRes = SpotifyApiClient.playViaConnect(
                        context = context,
                        trackUris = if (contextUri.isNullOrBlank()) trackUris else emptyList(),
                        contextUri = contextUri,
                        offsetUri = if (!contextUri.isNullOrBlank()) offsetUri else null
                    )
                    currentCoroutineContext().ensureActive()
                    if (retryRes == SpotifyConnectResult.Success) {
                        return
                    }
                }
                // Level 2.5: Background Spotify MediaSession is alive -> control via TransportControls (ZERO 2D window!)
                if (mediaBridge.hasSpotifySession() && title.isNotBlank()) {
                    if (mediaBridge.playInSpotifyBackground(title, artist, allowActivityFallback = false)) {
                        return
                    }
                }
            }
        } else {
            // Guest/unlinked mode: still try pure-background Spotify MediaSession first before opening any window
            mediaBridge.refreshSessions()
            if (mediaBridge.hasSpotifySession() && title.isNotBlank()) {
                if (mediaBridge.playInSpotifyBackground(title, artist, allowActivityFallback = false)) {
                    return
                }
            }
        }

        // Level 3: Last resort only when Spotify process was cold-killed by OS (one-time wakeup)
        currentCoroutineContext().ensureActive()
        showToast("正在唤醒 Spotify，开始播放后直接关掉它的窗口即可一直后台听")
        mediaBridge.playSpotifyUriAndReturn("$fallbackUri:play")
    }

    fun playCatalogTrackInSpace(
        track: CatalogTrack,
        queue: List<CatalogTrack>,
        contextUri: String? = null,
    ) {
        mediaBridge.cancelSpotifyDispatch()
        // 1. Bundled licensed demo or user's local SAF audio -> always play directly with Spatial DSP
        if (!track.localUri.isNullOrBlank()) {
            directEngine.playTrack(track, queue)
            activeTab = TAB_NOW_PLAYING
            return
        }

        // 2. Spotify App control path (when Spotify is connected or installed) —
        // ALWAYS route non-local tracks through Spotify instead of third-party streams or 30s previews!
        val spUri = track.spotifyUri?.takeIf { it.startsWith("spotify:track:") }
        if (spotifyAccount.isConnected || isSpotifyInstalled) {
            directEngine.deactivate()
            activeTab = TAB_NOW_PLAYING
            if (spUri != null) {
                val queueUris = buildList {
                    add(spUri)
                    val startIdx = queue.indexOfFirst { it.id == track.id }
                    if (startIdx >= 0) {
                        queue.drop(startIdx + 1)
                            .mapNotNull { it.spotifyUri?.takeIf { u -> u.startsWith("spotify:track:") } }
                            .take(20)
                            .forEach { add(it) }
                    }
                }
                mediaBridge.launchSpotifyPlayback(scope) {
                    dispatchSpotifySilently(
                        trackUris = queueUris,
                        contextUri = contextUri,
                        offsetUri = spUri,
                        fallbackUri = spUri,
                        title = track.title,
                        artist = track.artist
                    )
                }
            } else {
                // Catalog / discovery track without spotifyUri -> resolve on Spotify API or background Spotify search
                mediaBridge.launchSpotifyPlayback(scope) {
                    val resolvedUri = if (spotifyAccount.isConnected) {
                        val query = listOf(track.title, track.artist)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        SpotifyApiClient.searchTracks(context, query)
                            .firstOrNull { !it.spotifyUri.isNullOrBlank() }
                            ?.spotifyUri
                    } else null

                    currentCoroutineContext().ensureActive()
                    if (!resolvedUri.isNullOrBlank()) {
                        dispatchSpotifySilently(
                            trackUris = listOf(resolvedUri),
                            contextUri = null,
                            offsetUri = resolvedUri,
                            fallbackUri = resolvedUri,
                            title = track.title,
                            artist = track.artist
                        )
                    } else {
                        if (!mediaBridge.hasSpotifySession()) {
                            mediaBridge.wakeSpotifyInBackgroundSilently()
                            for (attempt in 0 until 4) {
                                delay(400L)
                                mediaBridge.refreshSessions()
                                if (mediaBridge.hasSpotifySession()) break
                            }
                        }
                        val ok = mediaBridge.playInSpotifyBackground(
                            track.title,
                            track.artist,
                            track.album,
                            allowActivityFallback = !mediaBridge.hasSpotifySession()
                        )
                        if (!ok) {
                            showToast("未找到 Spotify 对应曲目，请检查 Spotify 是否已登录")
                        }
                    }
                }
            }
            return
        }

        // 3. Experimental debug full-stream path (opt-in only)
        if (SourcePolicy.experimentalEnabled) {
            directEngine.playTrack(track, queue)
            activeTab = TAB_NOW_PLAYING
            return
        }

        // 4. Release compliant fallback (no Spotify installed/connected): official 30s preview or guide to Bundled/Local
        if (!track.previewUrl.isNullOrBlank()) {
            directEngine.playTrack(track, queue)
            if (previewNotifiedIds.add(track.id)) {
                showToast("试听片段 · 完整播放请连接 Spotify / 外部播放器，或使用本地曲库")
            }
            activeTab = TAB_NOW_PLAYING
        } else if (localMusic.bundledTracks.isNotEmpty()) {
            showToast("该曲目暂无试听，已切换至精选曲目")
            directEngine.playTrack(localMusic.bundledTracks.first(), localMusic.bundledTracks)
            activeTab = TAB_NOW_PLAYING
        } else {
            showToast("完整播放请连接 Spotify / 外部播放器，或使用本地曲库")
        }
    }

    fun playSpotifyContextSmart(playlistUri: String, title: String) {
        if (!spotifyAccount.isConnected && !isSpotifyInstalled) {
            val fallbackTracks = MusicCatalogRepository.curatedPlaylists
                .firstOrNull { playlistUri.contains(it.playlistId) }
                ?.let { playlistDetails[it.playlistId]?.tracks }
                .orEmpty()
                .ifEmpty { localMusic.bundledTracks }
                .ifEmpty { channelTracks[0].orEmpty() }
            if (fallbackTracks.isNotEmpty()) {
                playCatalogTrackInSpace(fallbackTracks.first(), fallbackTracks)
                return
            }
            showToast("完整播放请连接 Spotify / 外部播放器，或使用本地曲库")
            return
        }
        directEngine.deactivate()
        mediaBridge.launchSpotifyPlayback(scope) {
            dispatchSpotifySilently(
                contextUri = playlistUri,
                fallbackUri = playlistUri,
                title = title
            )
        }
        activeTab = TAB_NOW_PLAYING
    }

    fun toggleFloatingLyricsWindow() {
        if (SpatialPlaybackStateBus.isFloatingLyricsOpen.value) {
            runCatching {
                spatialNavigator.closeWindowContainer(
                    SpatialPlaybackStateBus.FLOATING_LYRICS_WINDOW_ID,
                    "floating_lyrics"
                )
            }
            SpatialPlaybackStateBus.setFloatingLyricsOpen(false)
        } else {
            runCatching {
                spatialNavigator.openWindowContainer(
                    SpatialPlaybackStateBus.FLOATING_LYRICS_WINDOW_ID,
                    "floating_lyrics",
                    Bundle()
                )
            }.onFailure { e ->
                android.util.Log.w("AuraSpatial", "openWindowContainer failed", e)
                showToast("拆出悬浮歌词窗失败，请重试")
            }
        }
    }

    LaunchedEffect(tide.visible) {
        if (tide.visible && SpatialPlaybackStateBus.isFloatingLyricsOpen.value) toggleFloatingLyricsWindow()
    }

    fun toggleCinemaDimming(
        forceTarget: Boolean? = null,
        fromMini: Boolean = false,
        restorePreviousWindow: Boolean = true,
    ) {
        val target = forceTarget ?: !SpatialPlaybackStateBus.isCinemaDimmed.value
        if (target == SpatialPlaybackStateBus.isCinemaDimmed.value) return
        scope.launch {
            if (target) {
                showSoundSanctuaryDialog = false
                isMvFullscreen = false
                val wasMini = fromMini || isMiniMode
                val openResult = runCatching {
                    spatialNavigator.openStage(
                        SpatialPlaybackStateBus.CINEMA_DIM_STAGE_ID,
                        StageStyle.Mixed,
                        Bundle(),
                        UpperLimbRenderMode.Default
                    )
                }.onFailure { e ->
                    android.util.Log.w("AuraSpatial", "openStage cinema dim failed", e)
                }.getOrNull()
                android.util.Log.i("AuraSpatial", "openStage room lightfield result=$openResult")
                if (openResult is OpenStageResult.Allowed) {
                    enteredImmersiveFromMini = wasMini
                    miniShowOverlay = false
                    isMiniMode = false
                    activeTab = TAB_NOW_PLAYING
                    SpatialPlaybackStateBus.setCinemaDimmed(true)
                } else {
                    showToast("开启全房光影失败，请重试")
                }
            } else {
                runCatching { spatialNavigator.closeStage() }
                    .onFailure { e -> android.util.Log.w("AuraSpatial", "closeStage failed", e) }
                SpatialPlaybackStateBus.setCinemaDimmed(false)
                if (restorePreviousWindow) {
                    if (enteredImmersiveFromMini) {
                        enteredImmersiveFromMini = false
                        isMiniMode = true
                        miniShowOverlay = false
                    } else {
                        restoringFullWindow = true
                    }
                } else {
                    enteredImmersiveFromMini = false
                }
            }
        }
    }

    /**
     * Enters Shared-Space Companion Mode: shrinks player to a 340x340 floating Mini Cover
     * and detaches the 760x186 Floating Lyrics bar WITHOUT calling openStage(), so other
     * Shared Space apps (Mac PICO Connect, Browser, Docs) remain visible right beside Aura Music!
     */
    fun enterSpaceCompanionMode(withRainAmbience: Boolean = false) {
        showSoundSanctuaryDialog = false
        isMvFullscreen = false
        activeTab = TAB_NOW_PLAYING
        miniShowOverlay = false
        if (withRainAmbience) {
            AmbientSoundscapeEngine.selectScene(AmbientScene.RAIN)
        }
        if (SpatialPlaybackStateBus.isCinemaDimmed.value) {
            toggleCinemaDimming(forceTarget = false, restorePreviousWindow = false)
        }
        if (!SpatialPlaybackStateBus.isFloatingLyricsOpen.value) {
            toggleFloatingLyricsWindow()
        }
        isMiniMode = true
    }

    fun addTrackToSpotifyQueue(track: CatalogTrack) {
        val spUri = track.spotifyUri ?: return
        if (!spotifyAccount.isConnected || !spUri.startsWith("spotify:track:")) return
        scope.launch {
            when (SpotifyApiClient.addToQueueViaConnect(context, spUri)) {
                SpotifyConnectResult.Success -> showToast("已加入下一首队列：${track.title}")
                SpotifyConnectResult.NoActiveDevice -> showToast("请先让 Spotify 处于播放或暂停状态")
                SpotifyConnectResult.PremiumRequired -> showToast("加入队列需要 Spotify Premium")
                else -> showToast("加入队列暂不可用")
            }
        }
    }

    fun openUserPlaylistDetail(pl: SpotifyUserPlaylist) {
        openedCollection = OpenedCollection.UserPlaylist(pl)
        if (userPlaylistTracks[pl.id].isNullOrEmpty()) {
            scope.launch {
                isLoadingUserPlaylistTracks = true
                val list = SpotifyApiClient.fetchPlaylistTracks(context, pl.id)
                userPlaylistTracks[pl.id] = list
                isLoadingUserPlaylistTracks = false
            }
        }
    }

    // Lifecycle & DebugBridge wiring
    DisposableEffect(Unit) {
        mediaBridge.start()
        DebugBridge.attachView(view)
        DebugBridge.attachMediaBridge(mediaBridge)
        DebugBridge.onSelectTab = { idx ->
            isMvFullscreen = false
            activeTab = idx.coerceIn(0, TAB_LIBRARY)
        }
        DebugBridge.onSelectSubPanel = { idx -> nowPlayingRightPanel = idx.coerceIn(0, 1) }
        DebugBridge.onSearchQuery = { q ->
            activeTab = TAB_SEARCH
            performTrackSearch(q)
        }
        DebugBridge.onOpenMv = {}
        DebugBridge.onToggleMotion = { motionCoverEnabled = !motionCoverEnabled }
        DebugBridge.onToggleBilingual = { bilingualEnabled = !bilingualEnabled }
        DebugBridge.onToggleMvFullscreen = {}
        DebugBridge.onToggleMiniMode = {
            if (isMiniMode) {
                isMiniMode = false
                miniShowOverlay = false
                restoringFullWindow = true
            } else {
                isMvFullscreen = false
                activeTab = TAB_NOW_PLAYING
                miniShowOverlay = false
                isMiniMode = true
            }
        }
        DebugBridge.onToggleMiniOverlay = {
            if (isMiniMode) miniShowOverlay = !miniShowOverlay
        }
        DebugBridge.onOpenBiliDialog = { show ->
            if (!SourcePolicy.experimentalEnabled) {
                showBiliDialog = false
            } else if (show) {
                showBiliDialog = true
                if (!biliAccount.isConnected) {
                    BilibiliAuthManager.startQrLogin(context) {
                        scope.launch {
                            showBiliDialog = false
                            selectedMv?.let { selectAndPlayMv(it, qn = 120, preservePosition = true) }
                        }
                    }
                }
            } else {
                BilibiliAuthManager.cancelQrLogin()
                showBiliDialog = false
            }
        }
        DebugBridge.onOpenLiked = {
            isMiniMode = false
            isMvFullscreen = false
            activeTab = TAB_LIBRARY
            openedCollection = OpenedCollection.LikedSongs
        }
        DebugBridge.onOpenPlaylist = { idx ->
            isMiniMode = false
            isMvFullscreen = false
            activeTab = TAB_LIBRARY
            val pl = spotifyAccount.userPlaylists.getOrNull(idx)
            if (pl != null) openUserPlaylistDetail(pl)
        }
        DebugBridge.onOpenCurated = { idx ->
            isMiniMode = false
            isMvFullscreen = false
            activeTab = TAB_LIBRARY
            val pl = MusicCatalogRepository.curatedPlaylists.getOrNull(idx)
            if (pl != null) openedCollection = OpenedCollection.CuratedPlaylist(pl)
        }
        DebugBridge.onToggleFloatingLyrics = { toggleFloatingLyricsWindow() }
        DebugBridge.onToggleCinemaDim = { toggleCinemaDimming() }
        DebugBridge.onOpenByokDialog = { show -> showSpotifyByokDialog = show }
        DebugBridge.onOpenSanctuaryDialog = { show -> showSoundSanctuaryDialog = show }
        DebugBridge.onSetSoundstage = { idx ->
            val mode = SpatialSoundstageMode.entries.getOrNull(idx) ?: SpatialSoundstageMode.SPATIAL_WIDE
            directEngine.setSoundstageMode(mode)
        }
        DebugBridge.onSetAmbientScene = { idx ->
            val scene = AmbientScene.entries.getOrNull(idx) ?: AmbientScene.OFF
            AmbientSoundscapeEngine.selectScene(scene)
        }
        DebugBridge.onEnterCompanion = { withRain -> enterSpaceCompanionMode(withRainAmbience = withRain) }
        DebugBridge.onPlayQuickIndex = { idx ->
            val tracks = localMusic.bundledTracks
                .ifEmpty { localMusic.localTracks }
                .ifEmpty { channelTracks[0].orEmpty() }
                .ifEmpty { spotifyAccount.topTracks }
            val target = tracks.getOrNull(idx)
            if (target != null) {
                playCatalogTrackInSpace(target, tracks)
            }
        }
        LocalFolderPickerBridge.onFolderPicked = { treeUri ->
            scope.launch {
                LocalMusicRepository.onTreeFolderSelected(context, treeUri)
                if (!tide.target && !tide.visible) {
                    openedCollection = OpenedCollection.LocalFolder
                    activeTab = TAB_LIBRARY
                }
            }
        }
        DebugBridge.onDumpState = {
            val energyNow = SpatialPlaybackStateBus.audioEnergy.value
            "tab=$activeTab mini=$isMiniMode miniOverlay=$miniShowOverlay mvFull=$isMvFullscreen biliDlg=$showBiliDialog " +
                "sanctuaryDlg=$showSoundSanctuaryDialog soundstage=${directState.soundstageMode} ambient=${ambientState.scene}(${(ambientState.volume * 100).toInt()}%) " +
                "pcmLive=${energyNow.isLivePcm}(src=${energyNow.sourceTag},visLive=${SystemAudioVisualizerBridge.confirmedLiveExternalAudio}) " +
                "bass=${"%.2f".format(energyNow.bass)} beat=${"%.2f".format(energyNow.beatPulse)} flux=${"%.2f".format(energyNow.melodyFlux)} " +
                "floatingLyrics=${SpatialPlaybackStateBus.isFloatingLyricsOpen.value} cinemaDim=${SpatialPlaybackStateBus.isCinemaDimmed.value} " +
                "byokDlg=$showSpotifyByokDialog webApiLiked=$webApiLiked lyrics=${lyricsPayload?.lines?.size ?: 0}(synced=${lyricsPayload?.isSynced}) " +
                "pos=${livePositionMs}ms dur=${activeDurationMs}ms view=${view.width}x${view.height}"
        }
        // The optional stage only reads the selected session after an explicit tap.
        val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                mediaBridge.refreshInteractiveState()
                mediaBridge.refreshSessions()
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            SystemAudioVisualizerBridge.stop()
            LocalFolderPickerBridge.onFolderPicked = null
            runCatching { view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener) }
            AmbientSoundscapeEngine.stop()
            directEngine.deactivate()
            mediaBridge.stop()
        }
    }

    LaunchedEffect(view) { DebugBridge.attachView(view) }

    LaunchedEffect(toastText) {
        if (toastText.isNotBlank()) {
            delay(2800)
            toastText = ""
        }
    }

    LaunchedEffect(Unit) {
        RemoteImageCache.init(context)
        LocalMusicRepository.initAndLoad(context)
        SpotifyApiClient.init(context)
    }

    LaunchedEffect(restoringFullWindow) {
        if (restoringFullWindow) {
            delay(420)
            restoringFullWindow = false
        }
    }

    LaunchedEffect(spotifyAccount.lastError) {
        if (spotifyAccount.lastError.isNotBlank()) {
            showToast(spotifyAccount.lastError)
        }
    }

    // Auto-select personal "我的常听" channel once Spotify Top Tracks arrive
    LaunchedEffect(spotifyAccount.isConnected, spotifyAccount.topTracks.size) {
        if (spotifyAccount.isConnected && spotifyAccount.topTracks.isNotEmpty() && !userTouchedChannel) {
            discoveryChannel = -1
        } else if (!spotifyAccount.isConnected && discoveryChannel == -1) {
            discoveryChannel = 0
        }
    }

    // Load discovery channel on demand (always preload channel 0 for guest quick-start)
    LaunchedEffect(discoveryChannel) {
        val target = if (discoveryChannel < 0) 0 else discoveryChannel
        if (channelTracks[target].isNullOrEmpty()) {
            isLoadingChannel = true
            val list = MusicCatalogRepository.fetchDiscoveryChannel(target)
            channelTracks[target] = list
            isLoadingChannel = false
        }
    }

    // Preload official Spotify playlists in background
    LaunchedEffect(Unit) {
        MusicCatalogRepository.curatedPlaylists.forEach { pl ->
            launch {
                val detail = MusicCatalogRepository.fetchSpotifyPlaylistDetail(pl.playlistId)
                if (detail != null) {
                    playlistDetails[pl.playlistId] = detail
                }
            }
        }
    }

    // Hand back cleanly if Spotify resumes externally
    LaunchedEffect(mediaState.isPlaying) {
        if (mediaState.isPlaying && directState.isActive && !directState.isLoading) {
            directEngine.deactivate()
        }
    }

    // Opening the tab never looks up an arbitrary track or starts playback.
    LaunchedEffect(activeTab) {
        if (activeTab == TAB_VIDEO) {
            if (SourcePolicy.bilibiliMvEnabled) BilibiliAuthManager.init(context)
        } else {
            isMvFullscreen = false
            stopMvRequest()
            selectedMv = null
            if (showBiliDialog) {
                BilibiliAuthManager.cancelQrLogin()
                showBiliDialog = false
            }
        }
    }

    // Position ticker (stable coroutine keys — never cancels/restarts every 220ms!)
    LaunchedEffect(isInteractive, isDirectMode, activeIsPlaying, mediaState.basePositionMs, mediaState.lastPositionUpdateElapsedMs) {
        if (!isDraggingSeek) {
            livePositionMs = if (isDirectMode) directEngine.state.value.positionMs else mediaState.currentPositionMs()
        }
        if (!isInteractive) return@LaunchedEffect
        while (true) {
            if (!mediaBridge.refreshInteractiveState()) break
            if (!isDraggingSeek) {
                livePositionMs = if (isDirectMode) directEngine.state.value.positionMs else mediaState.currentPositionMs()
            }
            delay(if (activeIsPlaying) 220L else 1200L)
        }
    }

    // Sync real Spotify Web API Liked status whenever track changes
    LaunchedEffect(catalogTrackKey, mediaState.mediaId, spotifyAccount.isConnected, isDirectMode) {
        webApiLiked = null
        val spId = mediaState.mediaId.takeIf { !isDirectMode && mediaState.packageName==SPOTIFY && it.contains("track:") }
        if (spotifyAccount.isConnected && spId != null) {
            webApiLiked = SpotifyApiClient.checkTrackSaved(context, spId)
        }
    }

    val missingArtist=activeArtist.isBlank() || (!isDirectMode &&
            ((mediaState.packageName==SPOTIFY && activeArtist.equals("Spotify",true)) ||
            (mediaState.packageName==NETEASE && activeArtist=="网易云音乐") ||
            (mediaState.packageName==QISHUI && activeArtist=="汽水音乐")))
    val covers=rememberMotionCovers(coverKey,activeTitle,activeArtist,
        motionCoverEnabled && !missingArtist, isInteractive && !lockWindow &&
            (activeTab==TAB_NOW_PLAYING || isMiniMode || isCinemaDimmed)) {
        coverKey==tide.coverProvider?.invoke()?.key
    }
    val canvasStream=covers.stream

    // Upgrade artwork + fetch clean synced lyrics (decoupled from bilingualEnabled so toggling "译" NEVER flashes loading!)
    LaunchedEffect(catalogTrackKey, mediaState.hasActiveSession, isDirectMode, mediaState.packageName) {
        highResArtwork = null
        if ((!isDirectMode && !mediaState.hasActiveSession) || activeTitle.isBlank() || activeTitle == "等待播放曲目") {
            return@LaunchedEffect
        }
        if (!isDirectMode && !supportedPlayer(mediaState.packageName)) {
            launch {
                val spUrl = mediaState.highResArtworkUrl
                val spBmp = if (!spUrl.isNullOrBlank()) RemoteImageCache.load(spUrl, maxDim = 900) else null
                if (spBmp != null) {
                    highResArtwork = spBmp
                } else {
                    val appleUrl = MusicCatalogRepository.lookupHighResArtworkUrl(activeTitle, activeArtist, activeAlbum)
                    if (!appleUrl.isNullOrBlank()) {
                        val bmp = RemoteImageCache.load(appleUrl, maxDim = 900)
                        if (bmp != null) {
                            highResArtwork = bmp
                        }
                    }
                }
            }
        }
    }

    // The desktop's frame clock may be suspended in the Stage. Subscribe to
    // the same playback state flows that own the transport, not to recomposition.
    // Cancel an in-flight lookup on a song change and never carry stale words.
    LaunchedEffect(tide, directEngine, mediaBridge) {
        combine(directEngine.state, mediaBridge.state) { direct, remote -> stageTrack(direct, remote) }
            .distinctUntilChanged()
            .onEach { track ->
                tide.trackLabel = track?.let { listOf(it.title,it.artist).filter(String::isNotBlank).joinToString("  ·  ") }.orEmpty()
                if(track?.key != lyricsPayload?.trackKey) { tide.dustCue=null; tide.lyricLine = "" }
            }
            // Streaming clients often deliver the media ID before the credits.
            // Recheck at metadata boundaries, never on a position notification.
            .distinctUntilChangedBy { it?.let { t ->
                listOf(t.key,t.artist.trim(),t.album.trim(),t.durationMs.toString())
            } }
            .collectLatest { track ->
                val preserve = track != null && track.key == lyricsPayload?.trackKey &&
                    lyricsPayload?.isSynced == true
                if(!preserve) {
                    tide.dustCue=null
                    tide.lyricLine = ""
                    lyricsPayload = null
                }
                isLoadingLyrics = false
                if(track==null) return@collectLatest
                if(track.bundled){
                    lyricsPayload = LyricsPayload(track.key, emptyList(), false, true, "Bundled")
                    return@collectLatest
                }
                isLoadingLyrics = !preserve
                try {
                    // Let a burst of partial notifications settle before issuing
                    // a lookup. A parked player may have no composition frames.
                    if (!track.source.startsWith("D:")) delay(200L)
                    val latest=stageTrack(directEngine.state.value, mediaBridge.state.value)
                        ?.takeIf { it.key == track.key } ?: return@collectLatest
                    fun accept(sheet:LyricsPayload,final:Boolean){
                        val current=stageTrack(directEngine.state.value,mediaBridge.state.value)
                        if(current!=latest || sheet.trackKey!=latest.key)return
                        val old=lyricsPayload?.takeIf { it.trackKey==latest.key }
                        if(old?.isSynced==true){
                            if(!final || !sheet.isSynced)return
                            if(old.lines.any{it.words.isNotEmpty()} && sheet.lines.none{it.words.isNotEmpty()})return
                        }
                        lyricsPayload=sheet
                        isLoadingLyrics=false
                    }
                    val base=MusicCatalogRepository.fetchLyrics(
                        latest.key,latest.title,latest.artist,latest.album,latest.durationMs,latest.source,latest.id
                    ){ early->accept(early,false) }
                    currentCoroutineContext().ensureActive()
                    accept(base,true)
                } catch(e: Exception){
                    currentCoroutineContext().ensureActive()
                    // Missing lyrics must not prevent playback or subsequent lookups.
                } finally {
                    isLoadingLyrics=false
                }
            }
    }
    // Independently of the desktop frame clock and the audio-analysis clock.
    // This reads the existing sheet only. Never start a lookup from the Stage.
    LaunchedEffect(tide, directEngine, mediaBridge) {
        while (true) {
            if (!tide.visible || !tide.target) {
                tide.dustCue=null
                tide.lyricLine = ""
                delay(160L)
                continue
            }
            val direct = directEngine.state.value
            val media = mediaBridge.state.value
            val track = stageTrack(direct, media)
            val sheet = lyricsPayload?.takeIf { it.trackKey == track?.key }
            tide.lyricHint = when {
                track == null -> "需先同步当前曲目"
                isLoadingLyrics -> "正在读取歌词"
                sheet?.isInstrumental == true -> "纯音乐"
                sheet?.isSynced != true || sheet.lines.isEmpty() -> "暂无同步歌词"
                else -> ""
            }
            if (!tide.lyricsVisible || tide.lyricHint.isNotEmpty()) {
                tide.dustCue=null
                tide.lyricLine = ""
                delay(125L)
                continue
            }
            val position = if (direct.isActive) directEngine.lyricPositionMs() else media.currentPositionMs()
            tide.lyricRate = if (direct.isActive) 1f else media.playbackSpeed
            tide.dustTime = position
            tide.lyricAtNs = android.os.SystemClock.elapsedRealtimeNanos()
            tide.lyricRunning = if (direct.isActive) direct.isPlaying else media.isPlaying
            val targetCue = nebulaWindow(sheet,track?.key,position,track?.durationMs ?: 0L)
            if (targetCue != tide.dustCue) {
                tide.dustFollowing = targetCue?.preload.orEmpty()
                tide.dustCue = targetCue
            }
            tide.lyricLine = nebulaLine(sheet, track?.key, position, track?.durationMs ?: 0L) { age, span ->
                tide.lyricAgeMs = age
                tide.lyricSpanMs = span
                tide.lyricAtNs = android.os.SystemClock.elapsedRealtimeNanos()
                tide.lyricRunning = if (direct.isActive) direct.isPlaying else media.isPlaying
            }
            // The per-frame clock handles individual words. Only the two-line
            // roster needs a timely wake-up near the next line.
            val nextLine = targetCue?.lines?.getOrNull(1)?.start
            val waitMs = if(nextLine == null) 40L else
                ((nextLine-position)/tide.lyricRate.coerceIn(.1f,4f)).toLong().coerceIn(2L,40L)
            delay(if (tide.lyricRunning) waitMs else 100L)
        }
    }

    // Lazily translate already-loaded lyrics when user turns "译" ON (zero reload / zero flicker!)
    LaunchedEffect(bilingualEnabled, currentLyrics) {
        val cur = currentLyrics ?: return@LaunchedEffect
        if (!bilingualEnabled || cur.lines.isEmpty()) return@LaunchedEffect
        if (cur.lines.any { !it.translation.isNullOrBlank() }) return@LaunchedEffect
        val translationKey=cur.trackKey+"\u0000"+cur.source+"\u0000"+cur.lines.hashCode()
        val translatedLines = MusicCatalogRepository.translateLyricsToChinese(translationKey, cur.lines)
        if (lyricsPayload === cur) {
            lyricsPayload = cur.copy(lines = translatedLines)
        }
    }

    val quickStartTracks = remember(
        spotifyAccount.isConnected,
        spotifyAccount.recentlyPlayed,
        spotifyAccount.topTracks,
        spotifyAccount.likedSongs,
        localMusic.bundledTracks,
        localMusic.localTracks,
        channelTracks[0]
    ) {
        if (spotifyAccount.isConnected) {
            spotifyAccount.recentlyPlayed
                .ifEmpty { spotifyAccount.topTracks }
                .ifEmpty { spotifyAccount.likedSongs }
                .ifEmpty { localMusic.bundledTracks }
                .ifEmpty { channelTracks[0].orEmpty() }
        } else {
            localMusic.bundledTracks
                .ifEmpty { localMusic.localTracks }
                .ifEmpty { channelTracks[0].orEmpty() }
        }
    }

    val noTitle = !mediaState.hasActiveSession || activeTitle.isBlank() || activeTitle == "等待播放曲目"
    val waitingExternal = !isDirectMode && noTitle && supportedPlayer(mediaState.packageName)
    val isIdleNowPlaying = !isDirectMode && !waitingExternal && noTitle

    // Do not fill empty fields of a remote session from an unrelated preview.
    val secondaryTitle = when {
        waitingExternal -> mediaState.sourceName
        isIdleNowPlaying -> quickStartTracks.firstOrNull()?.title ?: context.getString(com.taka.auravinyl.R.string.app_name)
        else -> activeTitle.ifBlank { context.getString(com.taka.auravinyl.R.string.app_name) }
    }
    val secondaryArtist = when {
        waitingExternal && !mediaState.hasListenerPermission -> "选择「同步封面」可显示曲名和歌手"
        waitingExternal -> "等待播放器提供曲目信息"
        isIdleNowPlaying -> quickStartTracks.firstOrNull()?.artist.orEmpty()
        else -> activeArtist
    }

    val idlePreviewArtwork = if (isIdleNowPlaying) {
        val firstTrack = quickStartTracks.firstOrNull()
        if (firstTrack != null) rememberTrackArtworkBitmap(firstTrack, maxDim = 640) else null
    } else null

    val displayArtwork = when {
        isDirectMode -> directState.artwork
        isIdleNowPlaying -> idlePreviewArtwork ?: mediaState.artwork
        supportedPlayer(mediaState.packageName) -> externalCover ?: mediaState.artwork
        else -> highResArtwork ?: mediaState.artwork
    }
    // A preview, local file or downloaded image belongs to the displayed
    // surface, never to the background controller's artwork cache.
    val alternate = isDirectMode || isIdleNowPlaying || displayArtwork !== mediaState.artwork
    val displayPalette = if (alternate) {
        var palette by remember(mediaBridge, displayArtwork) { mutableStateOf(AmbientPalette()) }
        LaunchedEffect(mediaBridge, displayArtwork) {
            if (displayArtwork != null) {
                palette = withContext(Dispatchers.Default) { mediaBridge.paletteForDisplay(displayArtwork) }
            }
        }
        palette
    } else mediaState.palette
    val accentColor by animateColorAsState(displayPalette.accent, tween(900), label = "uiAccent")

    // Sync real-time snapshot & transport actions to Shared Space Floating Lyrics Window
    LaunchedEffect(
        activeTrackKey,
        secondaryTitle,
        secondaryArtist,
        displayArtwork,
        displayPalette,
        activeIsPlaying,
        isIdleNowPlaying,
        livePositionMs,
        activeDurationMs,
        currentLyrics,
        isLoadingLyrics,
        bilingualEnabled,
        isCinemaDimmed
    ) {
        SpatialPlaybackStateBus.publish(
            SpatialNowPlayingSnapshot(
                trackKey = activeTrackKey,
                title = secondaryTitle,
                artist = secondaryArtist,
                artwork = displayArtwork,
                palette = displayPalette,
                isPlaying = activeIsPlaying,
                isIdle = isIdleNowPlaying,
                livePositionMs = livePositionMs,
                durationMs = activeDurationMs,
                lyricsPayload = currentLyrics,
                isLoadingLyrics = isLoadingLyrics,
                bilingualEnabled = bilingualEnabled,
                isCinemaDimmed = isCinemaDimmed,
            )
        )
    }

    DisposableEffect(isDirectMode, isIdleNowPlaying, quickStartTracks, waitingExternal, mediaState.packageName, mediaState.hasActiveSession) {
        val togglePlay: () -> Unit = {
            when {
                waitingExternal && !mediaState.hasActiveSession -> mediaBridge.openSourceApp(mediaState.packageName)
                        isDirectMode -> directEngine.togglePlayPause()
                isIdleNowPlaying && quickStartTracks.isNotEmpty() -> {
                    playCatalogTrackInSpace(quickStartTracks.first(), quickStartTracks)
                }
                else -> mediaBridge.togglePlayPause()
            }
        }
        val previous: () -> Unit = {
            if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious()
        }
        val next: () -> Unit = {
            if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext()
        }
        val toggleBilingual: () -> Unit = {
            bilingualEnabled = !bilingualEnabled
        }
        with(SpatialPlaybackStateBus) {
            onTogglePlay = togglePlay
            onPrev = previous
            onNext = next
            onToggleBilingual = toggleBilingual
        }
        onDispose {
            // A replacement window may already have published its own controls.
            with(SpatialPlaybackStateBus) {
                if (onTogglePlay === togglePlay) onTogglePlay = null
                if (onPrev === previous) onPrev = null
                if (onNext === next) onNext = null
                if (onToggleBilingual === toggleBilingual) onToggleBilingual = null
            }
        }
    }

    // --- PICO Spatial Top Floating TabBar Ornament (hidden in silent Mini Cover & Immersive Lightfield Mode) ---
    if (!isMiniMode && !isCinemaDimmed && !lockWindow) {
        TabBar {
            item(
                selected = activeTab == TAB_NOW_PLAYING,
                onClick = {
                    isMvFullscreen = false
                    activeTab = TAB_NOW_PLAYING
                },
                mainContent = {
                    AuraIcon(
                        AuraIconKind.MusicNote,
                        tint = if (activeTab == TAB_NOW_PLAYING) Color.White else Color.White.copy(alpha = 0.68f),
                        size = 20.dp
                    )
                },
                supportContent = { Text("正在播放") }
            )
            item(
                selected = activeTab == TAB_SEARCH,
                onClick = {
                    isMvFullscreen = false
                    activeTab = TAB_SEARCH
                },
                mainContent = {
                    AuraIcon(
                        AuraIconKind.Search,
                        tint = if (activeTab == TAB_SEARCH) Color.White else Color.White.copy(alpha = 0.68f),
                        size = 20.dp
                    )
                },
                supportContent = { Text("搜索发现") }
            )
            item(
                selected = activeTab == TAB_LIBRARY,
                onClick = {
                    isMvFullscreen = false
                    activeTab = TAB_LIBRARY
                },
                mainContent = {
                    AuraIcon(
                        AuraIconKind.Library,
                        tint = if (activeTab == TAB_LIBRARY) Color.White else Color.White.copy(alpha = 0.68f),
                        size = 20.dp
                    )
                },
                supportContent = { Text("歌单队列") }
            )
        }
    }

    // --- PICO Spatial Bottom Floating Mini-Player Toolbar ---
    // Only shown on Search & Library tabs (NEVER on Now Playing, MV Cinema, Mini, or Immersive Lightfield!)
    if (!isMiniMode && !lockWindow && !isCinemaDimmed && !isMvFullscreen && activeTab != TAB_NOW_PLAYING && activeTab != TAB_VIDEO) {
        Toolbar(cornerSize = 32.dp) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .auraHover()
                        .clickable { activeTab = TAB_NOW_PLAYING }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtworkThumb(bitmap = displayArtwork, size = 40.dp, corner = 10.dp)
                    Column(modifier = Modifier.width(190.dp)) {
                        Text(
                            text = activeTitle.ifBlank { context.getString(com.taka.auravinyl.R.string.app_name) },
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeArtist.ifBlank { mediaState.sourceName },
                            color = Color.White.copy(alpha = 0.64f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                GlassCircleButton(size = 36.dp, onClick = {
                    if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious()
                }) {
                    AuraIcon(AuraIconKind.Previous, size = 15.dp)
                }
                GlassCircleButton(
                    size = 42.dp,
                    containerColor = Color.White.copy(alpha = 0.94f),
                    borderColor = Color.White,
                    onClick = {
                        if (isDirectMode) directEngine.togglePlayPause() else mediaBridge.togglePlayPause()
                    }
                ) {
                    AuraIcon(
                        if (activeIsPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                        tint = Color(0xFF0A0D16),
                        size = 18.dp
                    )
                }
                GlassCircleButton(size = 36.dp, onClick = {
                    if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext()
                }) {
                    AuraIcon(AuraIconKind.Next, size = 15.dp)
                }
            }
        }
    }

    // --- Main Spatial Window Canvas (1180x660 Full <-> 340x340 Mini Cover <-> 700x690 Centered Immersive Lightfield!) ---
    // A transparent resizable window still exposes the system's four resize handles.
    // Lock to the user's actual panel size before the cover lifts, including on shells
    // where the Stage and the player share a host and minimization is unavailable.

    var playerSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val hiddenPlayer by remember(tide) {
        derivedStateOf {
            tide.visible && tide.target && tide.cardAlpha <= .001f && tide.ramp == 1f && TideWindow.current?.refreshingCover != true
        }
    }
    val windowSizeModifier = when {
        lockWindow && playerSize.width > 0 && playerSize.height > 0 -> {
            val width = with(density) { playerSize.width.toDp() }
            val height = with(density) { playerSize.height.toDp() }
            Modifier.windowConstraints(minWidth = width, minHeight = height, maxWidth = width, maxHeight = height)
        }
        isCinemaDimmed -> Modifier.windowConstraints(
            minWidth = 700.dp,
            minHeight = 690.dp,
            maxWidth = 700.dp,
            maxHeight = 690.dp
        )
        isMiniMode -> Modifier.windowConstraints(
            minWidth = 340.dp,
            minHeight = 340.dp,
            maxWidth = 340.dp,
            maxHeight = 340.dp
        )
        restoringFullWindow -> Modifier.windowConstraints(
            minWidth = 1180.dp,
            minHeight = 660.dp,
            maxWidth = 1180.dp,
            maxHeight = 660.dp
        )
        else -> Modifier.windowConstraints(
            minWidth = 960.dp,
            minHeight = 560.dp,
            maxWidth = 1520.dp,
            maxHeight = 900.dp
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(windowSizeModifier)
            .onSizeChanged { if (!lockWindow) playerSize = it }
            .then(if (isCinemaDimmed) Modifier else Modifier.clip(RoundedCornerShape(32.dp)))
    ) {
        // Keep the audio owner and its observers. Remove the full player from the XR sightline.

        if (isCinemaDimmed) {
            ImmersiveLightfieldHeroView(
                title = secondaryTitle,
                artist = secondaryArtist,
                artwork = displayArtwork,
                palette = displayPalette,
                isPlaying = activeIsPlaying,
                isInteractive = isInteractive,
                motionEnabled = motionCoverEnabled,
                motionStream = canvasStream,
                lyricsPayload = currentLyrics,
                positionProvider = { livePositionMs },
                bilingualEnabled = bilingualEnabled,
                showLyrics = showImmersiveLyrics,
                intensity = lightfieldIntensity,
                onTogglePlay = {
                    when {
                        waitingExternal && !mediaState.hasActiveSession -> mediaBridge.openSourceApp(mediaState.packageName)
                        isDirectMode -> directEngine.togglePlayPause()
                        isIdleNowPlaying && quickStartTracks.isNotEmpty() -> {
                            playCatalogTrackInSpace(quickStartTracks.first(), quickStartTracks)
                        }
                        else -> mediaBridge.togglePlayPause()
                    }
                },
                onPrev = { if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious() },
                onNext = { if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext() },
                onToggleShowLyrics = { SpatialPlaybackStateBus.setShowImmersiveLyrics(!showImmersiveLyrics) },
                onCycleIntensity = { SpatialPlaybackStateBus.cycleLightfieldIntensity() },
                onExitImmersive = { toggleCinemaDimming(forceTarget = false) }
            )
            return@Box
        }

        if (isMiniMode) {
            MiniCoverStage(
                title = secondaryTitle,
                artist = secondaryArtist,
                artwork = displayArtwork,
                palette = displayPalette,
                isPlaying = activeIsPlaying,
                isIdle = isIdleNowPlaying,
                isInteractive = isInteractive,
                showOverlay = miniShowOverlay,
                onShowOverlayChange = { miniShowOverlay = it },
                motionEnabled = motionCoverEnabled,
                motionStream = canvasStream,
                progressFraction = if (activeDurationMs > 0L) (livePositionMs.toFloat() / activeDurationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                volumeFraction = mediaState.volumeFraction,
                onSetVolume = { mediaBridge.setVolumeFraction(it) },
                onTogglePlay = {
                    when {
                        waitingExternal && !mediaState.hasActiveSession -> mediaBridge.openSourceApp(mediaState.packageName)
                        isDirectMode -> directEngine.togglePlayPause()
                        isIdleNowPlaying && quickStartTracks.isNotEmpty() -> {
                            playCatalogTrackInSpace(quickStartTracks.first(), quickStartTracks)
                        }
                        else -> mediaBridge.togglePlayPause()
                    }
                },
                onPrev = { if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious() },
                onNext = { if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext() },
                isFloatingLyricsOpen = isFloatingLyricsOpen,
                onToggleFloatingLyrics = { toggleFloatingLyricsWindow() },
                onEnterImmersiveLightfield = { toggleCinemaDimming(forceTarget = true, fromMini = true) },
                ambientScene = ambientState.scene,
                onExpand = {
                    miniShowOverlay = false
                    if (SpatialPlaybackStateBus.isCinemaDimmed.value) {
                        toggleCinemaDimming(forceTarget = false, restorePreviousWindow = false)
                    }
                    isMiniMode = false
                    restoringFullWindow = true
                }
            )
            return@Box
        }

        // Preserve the registered cover, player and texture owners. Do not place the
        // hidden subtree, so none of its controls can participate in pointer hit tests.
        Box(Modifier.fillMaxSize()
            .disableSpatialHoverEffect(lockWindow)
            .then(if (lockWindow) Modifier.clearAndSetSemantics {} else Modifier)
            .layout { measurable, constraints ->
                val panel = measurable.measure(constraints)
                layout(panel.width, panel.height) {
                    if (!hiddenPlayer) panel.place(0, 0)
                }
            }
            .graphicsLayer { alpha = tide.cardAlpha }) {
        LiquidMeshAuroraBackdrop(
            palette = displayPalette,
            isPlaying = activeIsPlaying,
            dimForVideo = activeTab == TAB_VIDEO,
            theaterDark = (activeTab == TAB_VIDEO && isMvFullscreen) || isCinemaDimmed,
            isInteractive = isInteractive && !lockWindow
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isMvFullscreen) 0.14f else 0.30f),
                            Color.White.copy(alpha = 0.06f),
                            Color.White.copy(alpha = if (isMvFullscreen) 0.10f else 0.20f)
                        )
                    ),
                    shape = RoundedCornerShape(32.dp)
                )
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when (activeTab) {
                TAB_NOW_PLAYING -> NowPlayingScreen(
                    tide = tide,
                    season = season,
                    onSource = { pkg ->
                        if (supportedPlayer(pkg)) {
                            season.cancel()
                            mediaBridge.selectSource(pkg)
                            if (directEngine.state.value.isActive) directEngine.deactivate()
                            mediaBridge.refreshSessions()
                        }
                    },
                    onLocal = {
                        if (localMusic.localTracks.isNotEmpty()) {
                            openedCollection = OpenedCollection.LocalFolder
                            activeTab = TAB_LIBRARY
                        } else if (!LocalFolderPickerBridge.pickFolder()) {
                            showToast("暂无法打开系统文件选择器")
                        }
                    },
                    onDemo = {
                        openedCollection = OpenedCollection.BundledDemo
                        activeTab = TAB_LIBRARY
                    },
                    syncCover = {
                        if (!mediaBridge.openNotificationListenerSettings()) {
                            showToast(context.getString(com.taka.auravinyl.R.string.media_ready_hint, context.getString(com.taka.auravinyl.R.string.app_name)))
                        }
                    },
                    mediaState = if (alternate) mediaState.copy(palette = displayPalette) else mediaState,
                    directState = directState,
                    spotifyAccount = spotifyAccount,
                    quickStartTracks = quickStartTracks,
                    isIdleNowPlaying = isIdleNowPlaying,
                    activeTitle = if(waitingExternal) secondaryTitle else activeTitle,
                    activeArtist = if(waitingExternal) secondaryArtist else activeArtist,
                    activeAlbum = activeAlbum,
                    activeDurationMs = activeDurationMs,
                    activeIsPlaying = activeIsPlaying,
                    isInteractive = isInteractive && !lockWindow,
                    suppressZDepth = showSoundSanctuaryDialog || showBiliDialog || showSpotifyByokDialog,
                    activeTrackKey = coverKey,
                    isTrackLiked = webApiLiked ?: mediaState.isLiked,
                    canToggleLike = !isIdleNowPlaying && (mediaState.likeAction != null || (mediaState.packageName==SPOTIFY && spotifyAccount.isConnected && mediaState.mediaId.contains("track:"))),
                    displayArtwork = displayArtwork,
                    motionCoverEnabled = motionCoverEnabled,
                    isLoadingCanvas = covers.loading,
                    covers = covers,
                    canvasStream = canvasStream,
                    onToggleMotionCover = {
                        motionCoverEnabled = !motionCoverEnabled
                    },
                    bilingualEnabled = bilingualEnabled,
                    onToggleBilingual = {
                        bilingualEnabled = !bilingualEnabled
                    },
                    isFloatingLyricsOpen = isFloatingLyricsOpen,
                    onToggleFloatingLyrics = { toggleFloatingLyricsWindow() },
                    soundstageMode = directState.soundstageMode,
                    ambientState = ambientState,
                    onOpenSoundSanctuary = { showSoundSanctuaryDialog = true },
                    isRoomLightfieldOn = isCinemaDimmed,
                    onToggleRoomLightfield = { toggleCinemaDimming() },
                    onEnterCompanionMode = { enterSpaceCompanionMode(withRainAmbience = false) },
                    isLoadingQuickStart = isLoadingChannel && quickStartTracks.isEmpty(),
                    positionProvider = { livePositionMs },
                    isDraggingSeek = isDraggingSeek,
                    dragSeekFraction = dragSeekFraction,
                    onSeekDrag = { f ->
                        isDraggingSeek = true
                        dragSeekFraction = f
                    },
                    onSeekFinish = {
                        val target = (dragSeekFraction * activeDurationMs).toLong()
                        if (isDirectMode) directEngine.seekTo(target) else mediaBridge.seekTo(target)
                        livePositionMs = target
                        isDraggingSeek = false
                    },
                    rightPanel = nowPlayingRightPanel,
                    onSelectRightPanel = { nowPlayingRightPanel = it },
                    lyricsPayload = currentLyrics,
                    isLoadingLyrics = isLoadingLyrics,
                    accentColor = accentColor,
                    onTogglePlay = {
                        when {
                            waitingExternal && !mediaState.hasActiveSession -> mediaBridge.openSourceApp(mediaState.packageName)
                        isDirectMode -> directEngine.togglePlayPause()
                            isIdleNowPlaying && quickStartTracks.isNotEmpty() -> {
                                playCatalogTrackInSpace(quickStartTracks.first(), quickStartTracks)
                            }
                            else -> mediaBridge.togglePlayPause()
                        }
                    },
                    onPrev = {
                        if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious()
                    },
                    onNext = {
                        if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext()
                    },
                    onToggleLike = {
                        val spId = mediaState.mediaId.takeIf { !isDirectMode && mediaState.packageName==SPOTIFY && it.contains("track:") }
                        if (spotifyAccount.isConnected && spId != null) {
                            val targetSave = !(webApiLiked ?: mediaState.isLiked)
                            webApiLiked = targetSave
                            scope.launch {
                                val ok = SpotifyApiClient.setTrackSaved(context, spId, targetSave)
                                if (ok) {
                                    showToast(if (targetSave) "已收藏到 Spotify 我喜欢的音乐" else "已从红心收藏移除")
                                } else if (mediaBridge.toggleLike()) {
                                    showToast(if (targetSave) "已收藏到 Spotify 喜欢" else "已取消 Spotify 收藏")
                                } else {
                                    webApiLiked = !targetSave
                                    showToast("收藏操作失败，请稍后重试")
                                }
                            }
                        } else if (mediaBridge.toggleLike()) {
                            showToast(if (mediaState.isLiked) "已取消 Spotify 收藏" else "已收藏到 Spotify 喜欢")
                        } else {
                            showToast("当前曲目未激活，播放后即可收藏")
                        }
                    },
                    onSkipSpotifyQueueItem = { q ->
                        directEngine.deactivate()
                        mediaBridge.skipToQueueItem(q.queueId)
                                            },
                    onSelectDirectQueueIndex = { idx -> directEngine.playQueueIndex(idx) },
                    onPlayQuickTrack = { track, list -> playCatalogTrackInSpace(track, list) },
                    onPlayLikedQuick = {
                        val songs = spotifyAccount.likedSongs
                        if (songs.isNotEmpty()) playCatalogTrackInSpace(songs.first(), songs)
                    },
                    onSeekToMs = { ms ->
                        if (isDirectMode) directEngine.seekTo(ms) else mediaBridge.seekTo(ms)
                        livePositionMs = ms
                    },
                    onOpenSearch = { activeTab = TAB_SEARCH },
                    onToggleShuffle = {
                        if (!mediaBridge.toggleShuffle()) {
                            showToast("请先播放 Spotify 曲目后再切换随机")
                        }
                    },
                    onToggleRepeat = {
                        if (!mediaBridge.toggleRepeat()) {
                            showToast("请先播放 Spotify 曲目后再切换循环")
                        }
                    },
                    onStartRadio = {
                        if (!mediaBridge.startRadio()) {
                            showToast("当前音源暂未提供相似电台指令")
                        }
                    },
                    onSetVolume = { mediaBridge.setVolumeFraction(it) }
                )

                TAB_SEARCH -> SearchDiscoverScreen(
                    searchInput = searchInput,
                    onSearchInputChange = { searchInput = it },
                    onSubmitSearch = { performTrackSearch(it) },
                    submittedSearch = submittedSearch,
                    isSearching = isSearching,
                    searchResults = searchResults,
                    discoveryChannel = discoveryChannel,
                    onSelectDiscoveryChannel = {
                        userTouchedChannel = true
                        discoveryChannel = it
                    },
                    channelTracks = if (discoveryChannel == -1) spotifyAccount.topTracks else channelTracks[discoveryChannel].orEmpty(),
                    hasTopTracks = spotifyAccount.isConnected && spotifyAccount.topTracks.isNotEmpty(),
                    isLoadingChannel = isLoadingChannel,
                    recentSearches = recentSearches,
                    isSpotifyConnected = spotifyAccount.isConnected,
                    accentColor = accentColor,
                    currentPlayingTitle = activeTitle,
                    currentPlayingArtist = activeArtist,
                    onPlayTrack = { track, list -> playCatalogTrackInSpace(track, list) },
                    onAddToQueue = { track -> addTrackToSpotifyQueue(track) },

                )

                TAB_LIBRARY -> LibraryQueueScreen(
                    state = mediaState,
                    spotifyAccount = spotifyAccount,
                    isSpotifyInstalled = isSpotifyInstalled,
                    localMusic = localMusic,
                    onPickLocalFolder = {
                        if (!LocalFolderPickerBridge.pickFolder()) {
                            showToast("暂无法打开系统文件选择器")
                        }
                    },
                    onRescanLocalFolder = {
                        scope.launch { LocalMusicRepository.scanSavedFolder(context, forceRefresh = true) }
                    },
                    onOpenLocalFolder = { openedCollection = OpenedCollection.LocalFolder },
                    onOpenBundledDemo = { openedCollection = OpenedCollection.BundledDemo },
                    auraFeaturedTracks = quickStartTracks,
                    onOpenDiscoveryChannel = { ch ->
                        userTouchedChannel = true
                        discoveryChannel = ch
                        activeTab = TAB_SEARCH
                    },
                    onConnectSpotify = {
                        if (!SpotifyApiClient.hasUsableClientId(context)) {
                            showSpotifyByokDialog = true
                            showToast("请先配置你的 Spotify Client ID（PKCE 安全授权）")
                        } else {
                            SpotifyApiClient.startLogin(context)
                                                    }
                    },
                    onRefreshSpotify = {
                        scope.launch {
                            SpotifyApiClient.refreshPersonalLibrary(context)
                                                    }
                    },
                    onDisconnectSpotify = {
                        SpotifyApiClient.logout(context)
                        openedCollection = null
                        showToast("已断开 Spotify 账号连接")
                    },
                    onOpenSpotifyByok = { showSpotifyByokDialog = true },
                    playlistDetails = playlistDetails,
                    userPlaylistTracks = userPlaylistTracks,
                    isLoadingUserPlaylistTracks = isLoadingUserPlaylistTracks,
                    isLoadingMoreCollection = isLoadingMoreCollection,
                    openedCollection = openedCollection,
                    onOpenLikedSongs = { openedCollection = OpenedCollection.LikedSongs },
                    onOpenUserPlaylist = { pl -> openUserPlaylistDetail(pl) },
                    onOpenCuratedPlaylist = { pl -> openedCollection = OpenedCollection.CuratedPlaylist(pl) },
                    onCloseCollection = { openedCollection = null },
                    onLoadMoreCollection = { col ->
                        if (!isLoadingMoreCollection) {
                            scope.launch {
                                isLoadingMoreCollection = true
                                when (col) {
                                    OpenedCollection.LikedSongs -> {
                                        val added = SpotifyApiClient.loadMoreLikedSongs(context)
                                                                            }
                                    is OpenedCollection.UserPlaylist -> {
                                        val updated = SpotifyApiClient.loadMorePlaylistTracks(context, col.playlist.id)
                                        userPlaylistTracks[col.playlist.id] = updated
                                    }
                                    is OpenedCollection.CuratedPlaylist -> Unit
                                    OpenedCollection.LocalFolder -> Unit
                                    OpenedCollection.BundledDemo -> Unit
                                }
                                isLoadingMoreCollection = false
                            }
                        }
                    },
                    onPlayPlaylistUri = { uri, title -> playSpotifyContextSmart(uri, title) },
                    onPlayLikedSongs = {
                        val songs = spotifyAccount.likedSongs
                        if (songs.isNotEmpty()) {
                            playCatalogTrackInSpace(songs.first(), songs)
                        }
                    },
                    onPlayCollectionTrack = { track, allTracks, ctxUri ->
                        playCatalogTrackInSpace(track, allTracks, contextUri = ctxUri)
                    },
                    onAddToQueue = { track -> addTrackToSpotifyQueue(track) },

                    accentColor = accentColor,
                    currentPlayingTitle = activeTitle,
                    currentPlayingArtist = activeArtist,
                    onSkipQueueItem = { q ->
                        directEngine.deactivate()
                        mediaBridge.skipToQueueItem(q.queueId)
                                                activeTab = TAB_NOW_PLAYING
                    }
                )

                TAB_VIDEO -> VideoCinemaScreen(
                    query = mvSearchInput,
                    onQueryChange = { mvSearchInput = it },
                    onSubmitSearch = { openMvForQuery(it) },
                    onMatchCurrentTrack = {
                        val q = listOf(activeTitle, activeArtist)
                            .filter { it.isNotBlank() && it != "等待播放曲目" }
                            .joinToString(" ")

                        openMvForQuery(q, matchedKey = catalogTrackKey)
                    },
                    currentTrackLabel = activeTitle.takeIf { it.isNotBlank() && it != "等待播放曲目" },
                    hasNewTrackToSync = !isIdleNowPlaying && lastMvMatchedTrackKey.isNotBlank() && lastMvMatchedTrackKey != catalogTrackKey,
                    mvItems = mvItems,
                    isLoadingList = isLoadingMvList,
                    selectedMv = selectedMv,
                    activeStream = activeVideoStream,
                    isResolvingStream = isResolvingStream,
                    errorMessage = mvError,
                    isFullscreen = isMvFullscreen,
                    isCinemaDimmed = isCinemaDimmed,
                    isInteractive = isInteractive,
                    volumeFraction = mediaState.volumeFraction,
                    onSetVolume = { mediaBridge.setVolumeFraction(it) },
                    initialSeekMs = mvInitialSeekMs,
                    onPositionChanged = { mvLivePositionMs = it },
                    onToggleFullscreen = { isMvFullscreen = !isMvFullscreen },
                    onToggleCinemaDim = { toggleCinemaDimming() },
                    biliAccount = biliAccount,
                    onOpenBiliAccount = {
                        if (SourcePolicy.bilibiliMvEnabled) {
                            showBiliDialog = true
                            if (!biliAccount.isConnected) {
                                BilibiliAuthManager.startQrLogin(context) {
                                    scope.launch {
                                        showBiliDialog = false
                                        selectedMv?.let { selectAndPlayMv(it, qn = 120, preservePosition = true) }
                                    }
                                }
                            }
                        }
                    },
                    onSelectQuality = { qn ->
                        selectedMv?.let {
                                                        selectAndPlayMv(it, qn = qn, preservePosition = true)
                        }
                    },
                    onRetryCurrentMv = {
                        val item = selectedMv
                        if (item == null) openMvForQuery(mvSearchInput, matchedKey = lastMvMatchedTrackKey)
                        else {
                            MusicCatalogRepository.clearVideoStreamCache()
                            selectAndPlayMv(item, qn = preferredMvQn, preservePosition = true)
                        }
                    },
                    accentColor = accentColor,
                    onSelectMv = { selectAndPlayMv(it, preservePosition = false) },
                    onVideoPlaybackStarted = {
                        if (directState.isActive && directState.isPlaying) {
                            directEngine.pause()
                        }
                        mediaBridge.pauseIfPlaying()
                    },
                    onBackToAudio = {
                        isMvFullscreen = false
                        activeTab = TAB_NOW_PLAYING
                    }
                )
            }
        }

        // Bilibili account overlay for the cinema
        if (SourcePolicy.bilibiliMvEnabled && activeTab == TAB_VIDEO && showBiliDialog) {
            BilibiliLoginOverlay(
                account = biliAccount,
                accentColor = accentColor,
                onRefreshQr = {
                    BilibiliAuthManager.startQrLogin(context) {
                        scope.launch {
                            showBiliDialog = false
                                                        selectedMv?.let { selectAndPlayMv(it, qn = 120, preservePosition = true) }
                        }
                    }
                },
                onLogout = {
                    BilibiliAuthManager.logout(context)
                    showToast("已退出哔哩哔哩账号")
                    showBiliDialog = false
                },
                onDismiss = {
                    BilibiliAuthManager.cancelQrLogin()
                    showBiliDialog = false
                }
            )
        }

        // Spotify BYOK (Bring Your Own Client ID) Setup Modal Overlay
        if (showSpotifyByokDialog) {
            SpotifyByokOverlay(
                currentCustomId = spotifyAccount.customClientId,
                accentColor = accentColor,
                onSave = { newId ->
                    SpotifyApiClient.setCustomClientId(context, newId)
                    showSpotifyByokDialog = false
                    showToast(
                        if (newId.isBlank()) "已恢复默认 Spotify Client ID"
                        else "已保存自定义 Spotify Client ID，点「立即连接」即可授权"
                    )
                },
                onDismiss = { showSpotifyByokDialog = false }
            )
        }

        // Spatial Soundstage DSP & Offline Ambient Focus Sanctuary Modal
        if (showSoundSanctuaryDialog) {
            SpatialSoundSanctuaryOverlay(
                soundstageMode = directState.soundstageMode,
                isDirectAudioActive = isDirectMode,
                isCinemaDimmed = isCinemaDimmed,
                lightfieldIntensity = lightfieldIntensity,
                ambientState = ambientState,
                accentColor = accentColor,
                onSelectSoundstage = { mode ->
                    directEngine.setSoundstageMode(mode)
                },
                onSelectAmbientScene = { scene ->
                    AmbientSoundscapeEngine.selectScene(scene)
                },
                onAmbientVolumeChange = { vol ->
                    AmbientSoundscapeEngine.setVolume(vol)
                },
                onToggleCinemaDim = {
                    toggleCinemaDimming()
                },
                onSelectLightfieldIntensity = { level ->
                    SpatialPlaybackStateBus.setLightfieldIntensity(level)
                },
                onStartFocusCompanion = {
                    enterSpaceCompanionMode(withRainAmbience = true)
                },
                onDismiss = { showSoundSanctuaryDialog = false }
            )
        }

        }
        // Keep the cover registered on both ramps. This shield is a sibling of the
        // player and *below* the stage controls, so all four corners are inert
        // even on shells that cannot minimize the player window.
        if (lockWindow) {
            Box(Modifier.fillMaxSize()
                .disableSpatialHoverEffect(true)
                .clearAndSetSemantics {}
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                })
        }
        BloomPortrait(tide)
        if ((tide.visible || tide.target) && TideWindow.touchView(tide) == null) TideReturn(tide)

        // Subtle floating status toast
        AnimatedVisibility(
            visible = toastText.isNotBlank() && !lockWindow,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xD80D1220))
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuraIcon(AuraIconKind.Sparkles, tint = accentColor, size = 14.dp)
                Text(
                    text = toastText,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )
            }
        }
    }
}

// ============================================================================
// SCREEN 0: NOW PLAYING (Motion Canvas Cover + Bilingual Apple Lyrics + Tactile Seek)
// ============================================================================

@Composable
private fun NowPlayingScreen(
    tide:TideSession,
    season:SeasonLaunch,
    onSource: (String) -> Unit,
    onLocal: () -> Unit,
    onDemo: () -> Unit,
    syncCover: () -> Unit,
    mediaState: NowPlayingState,
    directState: DirectPlayerState,
    spotifyAccount: SpotifyAccountState,
    quickStartTracks: List<CatalogTrack>,
    isIdleNowPlaying: Boolean,
    activeTitle: String,
    activeArtist: String,
    activeAlbum: String,
    activeDurationMs: Long,
    activeIsPlaying: Boolean,
    isInteractive: Boolean,
    suppressZDepth: Boolean = false,
    activeTrackKey: String,
    isTrackLiked: Boolean,
    canToggleLike: Boolean,
    displayArtwork: Bitmap?,
    motionCoverEnabled: Boolean,
    isLoadingCanvas: Boolean,
    covers:MotionCovers?=null,
    canvasStream: ResolvedVideoStream?,
    onToggleMotionCover: () -> Unit,
    bilingualEnabled: Boolean,
    onToggleBilingual: () -> Unit,
    isFloatingLyricsOpen: Boolean,
    onToggleFloatingLyrics: () -> Unit,
    soundstageMode: SpatialSoundstageMode,
    ambientState: AmbientSoundscapeState,
    onOpenSoundSanctuary: () -> Unit,
    isRoomLightfieldOn: Boolean,
    onToggleRoomLightfield: () -> Unit,
    onEnterCompanionMode: () -> Unit,
    isLoadingQuickStart: Boolean,
    positionProvider: () -> Long,
    isDraggingSeek: Boolean,
    dragSeekFraction: Float,
    onSeekDrag: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    rightPanel: Int,
    onSelectRightPanel: (Int) -> Unit,
    lyricsPayload: LyricsPayload?,
    isLoadingLyrics: Boolean,
    accentColor: Color,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onSkipSpotifyQueueItem: (QueueTrack) -> Unit,
    onSelectDirectQueueIndex: (Int) -> Unit,
    onPlayQuickTrack: (CatalogTrack, List<CatalogTrack>) -> Unit,
    onPlayLikedQuick: () -> Unit,
    onSeekToMs: (Long) -> Unit,

    onOpenSearch: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onStartRadio: () -> Unit,
    onSetVolume: (Float) -> Unit,
) {
    var skyOpen by remember(tide) { mutableStateOf(false) }
    var coverOpen by remember(activeTrackKey) { mutableStateOf(false) }
    LaunchedEffect(tide.visible) { if (tide.visible) { skyOpen = false; coverOpen=false } }
    fun toggleSky() { season.cancel(); coverOpen=false; skyOpen=!skyOpen }
    val isDirect = directState.isActive
    val queueCount = if (isDirect) directState.queue.size else mediaState.queue.size
    val isIdleWithQuickStart = isIdleNowPlaying && quickStartTracks.isNotEmpty()
    val hasNonChineseLyrics = remember(lyricsPayload?.trackKey, lyricsPayload?.lines?.size) {
        val sample = lyricsPayload?.lines?.take(10)?.joinToString("") { it.text }.orEmpty()
        if (sample.isBlank()) false
        else {
            val hasKanaOrHangul = sample.any { it.code in 0x3040..0x30FF || it.code in 0xAC00..0xD7AF }
            val cjkCount = sample.count { it.code in 0x4E00..0x9FFF }
            hasKanaOrHangul || (cjkCount.toFloat() / sample.length.toFloat()) <= 0.35f
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 36.dp, end = 36.dp, top = 22.dp, bottom = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // LEFT COLUMN
        Column(
            modifier = Modifier
                .weight(0.45f)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            NowPlayingLeftHeader(
                skyAction = { SkyEntry(tide, skyOpen, accentColor, ::toggleSky) },
                isDirect = isDirect,
                isDirectLoading = directState.isLoading,
                directStatusLabel = directState.statusLabel,
                activeIsPlaying = activeIsPlaying,
                hasListenerPermission = mediaState.hasListenerPermission,
                hasActiveSession = mediaState.hasActiveSession,
                isIdleNowPlaying = isIdleNowPlaying,
                sourceName = mediaState.sourceName,
                spotifyDisplayName = spotifyAccount.profile?.displayName,
                motionCoverEnabled = motionCoverEnabled,
                isLoadingCanvas = isLoadingCanvas,
                hasCanvasStream = canvasStream != null,
                accentColor = accentColor,
                isRoomLightfieldOn = isRoomLightfieldOn,
                onChooseSource = ::toggleSky,
                onToggleMotionCover = {
                    season.cancel()
                    skyOpen=false
                    if(!motionCoverEnabled || covers==null) onToggleMotionCover()
                    coverOpen=!coverOpen || !motionCoverEnabled
                },
                onToggleRoomLightfield = onToggleRoomLightfield,
                onEnterCompanionMode = onEnterCompanionMode
            )

            SpatialAlbumStage(
                registration = tide,
                trackKey = activeTrackKey,
                artwork = displayArtwork,
                palette = mediaState.palette,
                isPlaying = activeIsPlaying,
                isInteractive = isInteractive,
                suppressZDepth = suppressZDepth,
                motionEnabled = motionCoverEnabled,
                motionStream = canvasStream,
                onMotionError = { covers?.unavailable(it) },
                size = 276.dp,
                onTogglePlay = onTogglePlay
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val idleLead = quickStartTracks.firstOrNull()
                NowPlayingTrackMetaAndSeek(
                    isDirect = isDirect,
                    isIdleNowPlaying = isIdleNowPlaying,
                    isLoadingQuickStart = isLoadingQuickStart,
                    idleLeadTitle = idleLead?.title,
                    idleLeadArtist = idleLead?.artist,
                    activeTitle = activeTitle,
                    activeArtist = activeArtist,
                    activeAlbum = activeAlbum,
                    directError = directState.error,
                    isTrackLiked = isTrackLiked,
                    canToggleLike = canToggleLike,
                    onToggleLike = onToggleLike,
                    activeDurationMs = if (isIdleNowPlaying) idleLead?.durationMs ?: 0L else activeDurationMs,
                    positionProvider = positionProvider,
                    isDraggingSeek = isDraggingSeek,
                    dragSeekFraction = dragSeekFraction,
                    onSeekDrag = onSeekDrag,
                    onSeekFinish = onSeekFinish
                )

                Spacer(Modifier.height(10.dp))

                NowPlayingTransportControls(
                    isIdleNowPlaying = isIdleNowPlaying,
                    isLoadingPlay = (isIdleNowPlaying && isLoadingQuickStart) || (isDirect && directState.isLoading),
                    activeIsPlaying = activeIsPlaying,
                    onPrev = onPrev,
                    onTogglePlay = onTogglePlay,
                    onNext = onNext
                )
            }
        }

        // RIGHT COLUMN: Luminous Borderless Glass Lyrics & Live Queue Panel (24dp concentric corner)
        Column(
            modifier = Modifier
                .weight(0.55f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(28.dp))
                .border(1.dp,Color.White.copy(.12f),RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color.White.copy(.07f),Color(0x160B1222))))
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            val localKind = directState.currentTrack?.source.takeIf { isDirect }
            if (coverOpen && motionCoverEnabled && covers!=null) {
                MotionCoverPanel(covers,accentColor,
                    syncCover.takeUnless { isDirect || mediaState.hasListenerPermission },
                    disable={ coverOpen=false; onToggleMotionCover() },
                    close={ coverOpen=false })
                return@Column
            }
            if (skyOpen) {
                SkyPanel(tide, accentColor, onSource, onLocal, onDemo, localKind, mediaState.packageName,
                    syncCover.takeUnless { isDirect || mediaState.hasListenerPermission }) {
                    skyOpen = false
                }
                return@Column
            }
            SourceSelector(tide, localKind, mediaState.packageName, accentColor,
                { season.cancel(); onLocal() }, { season.cancel(); onDemo() }) { pkg ->
                onSource(pkg)
                skyOpen = true
            }
            Spacer(Modifier.height(12.dp))
            SeasonCard(season, tide, mediaState.packageName, isIdleWithQuickStart)
            Spacer(Modifier.height(10.dp))
            NowPlayingRightHeader(
                isDirect = isDirect,
                isIdleWithQuickStart = isIdleWithQuickStart,
                rightPanel = rightPanel,
                queueCount = queueCount,
                showTranslateToggle = hasNonChineseLyrics,
                bilingualEnabled = bilingualEnabled,
                soundstageMode = soundstageMode,
                ambientState = ambientState,
                isFloatingLyricsOpen = isFloatingLyricsOpen,
                accentColor = accentColor,
                onSelectRightPanel = onSelectRightPanel,
                onToggleBilingual = onToggleBilingual,
                onOpenSoundSanctuary = onOpenSoundSanctuary,
                onToggleFloatingLyrics = onToggleFloatingLyrics
            )

            Spacer(Modifier.height(14.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (rightPanel == 0) {
                    if (isIdleWithQuickStart) {
                        QuickStartStagePanel(
                            spotifyAccount = spotifyAccount,
                            tracks = quickStartTracks,
                            accentColor = accentColor,
                            onPlayTrack = onPlayQuickTrack,
                            onPlayLiked = onPlayLikedQuick,
                            onOpenSearch = onOpenSearch
                        )
                    } else {
                        SyncedLyricsView(
                            payload = lyricsPayload,
                            bilingualEnabled = bilingualEnabled,
                            isLoading = isLoadingLyrics,
                            positionMs = positionProvider(),
                            isPlaying = activeIsPlaying,
                            suppressZDepth = suppressZDepth,
                            trackTitle = activeTitle,
                            trackArtist = activeArtist,
                            accentColor = accentColor,
                            onSeekToMs = onSeekToMs,

                        )
                    }
                } else if (isDirect) {
                    DirectQueueView(
                        queue = directState.queue,
                        activeIndex = directState.queueIndex,
                        isPlaying = directState.isPlaying,
                        accentColor = accentColor,
                        onSelectIndex = onSelectDirectQueueIndex
                    )
                } else {
                    UpNextQueueView(
                        queue = mediaState.queue,
                        isPlaying = mediaState.isPlaying,
                        accentColor = accentColor,
                        onSelectQueueItem = onSkipSpotifyQueueItem
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            NowPlayingControlStrip(
                isDirect = isDirect,
                isIdleNowPlaying = isIdleNowPlaying,
                mediaState = mediaState,
                accentColor = accentColor,
                onToggleShuffle = onToggleShuffle,
                onToggleRepeat = onToggleRepeat,
                onStartRadio = onStartRadio,
                onSetVolume = onSetVolume
            )
        }
    }
}

@Composable
private fun QuickStartStagePanel(
    spotifyAccount: SpotifyAccountState,
    tracks: List<CatalogTrack>,
    accentColor: Color,
    onPlayTrack: (CatalogTrack, List<CatalogTrack>) -> Unit,
    onPlayLiked: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (spotifyAccount.isConnected && spotifyAccount.likedSongs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .auraHover()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF4F46E5).copy(alpha = 0.72f),
                                Color(0xFF9333EA).copy(alpha = 0.62f),
                                Color(0xFFEC4899).copy(alpha = 0.56f)
                            )
                        )
                    )
                    .clickable(onClick = onPlayLiked)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    AuraIcon(AuraIconKind.HeartFilled, tint = Color.White, size = 20.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("继续播放 · 我喜欢的音乐", color = Color.White, fontSize = 17.sp)
                    Text(
                        text = "${spotifyAccount.likedTotal.coerceAtLeast(spotifyAccount.likedSongs.size)} 首红心收藏",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f)),
                    contentAlignment = Alignment.Center
                ) {
                    AuraIcon(AuraIconKind.Play, tint = Color(0xFF0A0D16), size = 16.dp)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (spotifyAccount.isConnected) "最近听过" else "精选推荐",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 17.sp, fontWeight = FontWeight.Medium
            )
            Text(
                text = "搜索更多",
                color = androidx.compose.ui.graphics.lerp(accentColor,Color.White,.62f),
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        val quickGrid = tracks.take(8)
        val spacious = quickGrid.size <= 3
        LazyVerticalGrid(
            columns = GridCells.Fixed(if(spacious) 1 else 2),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(quickGrid, key = { idx, track -> "qs_${track.id}_$idx" }) { _, track ->
                val bmp = rememberTrackArtworkBitmap(track, maxDim = 200)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable { onPlayTrack(track, tracks) }
                        .padding(horizontal = 12.dp, vertical = if (spacious) 10.dp else 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if(spacious)18.dp else 10.dp)
                ) {
                    ArtworkThumb(bitmap = bmp, size = 48.dp, corner = 11.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontWeight = FontWeight.Medium, fontSize = if(spacious)18.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(track.artist, color = Color.White.copy(alpha = 0.74f), fontSize = if(spacious)15.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if(spacious && track.durationMs>0L)Text(formatDurationMs(track.durationMs),color=Ivory.copy(.70f),fontSize=15.sp,modifier=Modifier.padding(end=10.dp))
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsView(
    payload: LyricsPayload?,
    bilingualEnabled: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    isPlaying: Boolean,
    suppressZDepth: Boolean = false,
    trackTitle: String,
    trackArtist: String,
    accentColor: Color,
    onSeekToMs: (Long) -> Unit,

) {
    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 24.dp)
                Spacer(Modifier.height(12.dp))
                Text("正在查找同步歌词…", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
            }
        }
        return
    }

    val lines = payload?.lines.orEmpty()
    if (lines.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 28.dp)
            ) {
                LiveAudioWaveBars(
                    isPlaying = isPlaying,
                    color = accentColor,
                    barCount = 13,
                    height = 46.dp,
                    barWidth = 4.5.dp
                )
                Spacer(Modifier.height(22.dp))
                Text(
                    text = if (payload?.isInstrumental == true) "纯音乐" else "暂无同步歌词",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 20.sp
                )
                val emptySub = listOf(trackTitle, trackArtist)
                    .filter { it.isNotBlank() && it != "等待播放曲目" }
                    .joinToString("  ·  ")
                if (emptySub.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = emptySub,
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        return
    }

    val activeIndex = remember(lines, positionMs, payload?.isSynced) {
        if (payload?.isSynced != true) -1
        else {
            var idx = -1
            for (i in lines.indices) {
                if (lines[i].timeMs <= positionMs + 280L) idx = i else break
            }
            idx
        }
    }

    val listState = rememberLazyListState()
    val lyricsScope = rememberCoroutineScope()
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var userPausedFollowUntilMs by remember { mutableLongStateOf(0L) }
    var isUserBrowsingLyrics by remember { mutableStateOf(false) }
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()

    // Reset browse state & scroll position cleanly on every track change
    LaunchedEffect(payload?.trackKey) {
        isUserBrowsingLyrics = false
        userPausedFollowUntilMs = 0L
        runCatching { listState.scrollToItem(0, 0) }
    }

    // ONLY real user drag gestures pause auto-follow (programmatic animateScrollToItem NEVER triggers this!)
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            isUserBrowsingLyrics = true
            userPausedFollowUntilMs = SystemClock.elapsedRealtime() + 4500L
        } else if (isUserBrowsingLyrics) {
            delay(4500L)
            if (SystemClock.elapsedRealtime() >= userPausedFollowUntilMs) {
                isUserBrowsingLyrics = false
            }
        }
    }

    LaunchedEffect(activeIndex, viewportHeightPx, isUserBrowsingLyrics) {
        if (activeIndex >= 0 && !isUserBrowsingLyrics) {
            val offsetPx = if (viewportHeightPx > 0) -(viewportHeightPx * 0.28f).toInt() else 0
            listState.animateScrollToItem(activeIndex, scrollOffset = offsetPx)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportHeightPx = it.height }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.08f to Color.Black,
                            0.86f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Apple Music style quiet breathing dots during intro (no text clutter, fades smoothly without layout jump)
                if (payload?.isSynced == true && activeIndex == -1) {
                    item(key = "prelude_dots") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            LiveAudioWaveBars(
                                isPlaying = isPlaying,
                                color = Color.White.copy(alpha = 0.72f),
                                barCount = 3,
                                height = 14.dp,
                                barWidth = 3.5.dp
                            )
                        }
                    }
                }

                itemsIndexed(lines, key = { idx, l -> "lrc_${idx}_${l.timeMs}" }) { index, line ->
                    val isCurrent = index == activeIndex
                    val isPreludeNext = payload?.isSynced == true && activeIndex == -1 && index == 0
                    val dist = if (activeIndex >= 0) kotlin.math.abs(index - activeIndex) else index + 1
                    val targetAlpha = when {
                        payload?.isSynced != true -> 0.90f
                        isUserBrowsingLyrics -> if (isCurrent) 1.0f else 0.84f
                        isCurrent -> 1.0f
                        isPreludeNext -> 0.88f
                        dist == 1 -> 0.48f
                        dist == 2 -> 0.36f
                        else -> 0.30f
                    }
                    // Apple Music visionOS optical depth-of-field blur: active line razor sharp, distant lines softly defocused
                    val targetBlur = when {
                        payload?.isSynced != true || isUserBrowsingLyrics -> 0.dp
                        isCurrent || isPreludeNext -> 0.dp
                        dist == 1 -> 1.0.dp
                        dist == 2 -> 2.0.dp
                        else -> 3.0.dp
                    }
                    val animAlpha by animateFloatAsState(targetAlpha, tween(340), label = "lrcAlpha")
                    val animBlur by animateDpAsState(targetBlur, tween(360), label = "lrcBlur")
                    // Uniform 28sp font size prevents relayout/wrapping jumps on line transitions; scale + alpha + blur + Z drive focus
                    val animScale by animateFloatAsState(
                        targetValue = if (isCurrent) 1.02f else 0.93f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 230f),
                        label = "lrcScale"
                    )
                    // True stereoscopic Z-axis depth stratification (flattened to 0dp whenever a modal is open!)
                    val animZ by animateDpAsState(
                        targetValue = when {
                            suppressZDepth -> 0.dp
                            isCurrent -> 24.dp
                            dist == 1 && !isUserBrowsingLyrics -> 6.dp
                            else -> 0.dp
                        },
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 210f),
                        label = "lrcZ"
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(z = animZ)
                            .clip(RoundedCornerShape(16.dp))
                            .auraHover()
                            .clickable(enabled = payload?.isSynced == true) {
                                isUserBrowsingLyrics = false
                                onSeekToMs(line.timeMs)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .then(if (animBlur > 0.1.dp) Modifier.blur(animBlur) else Modifier)
                            .graphicsLayer {
                                alpha = animAlpha
                                scaleX = animScale
                                scaleY = animScale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                    ) {
                        Text(
                            text = line.text,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 36.sp
                        )
                        if (bilingualEnabled && !line.translation.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = line.translation,
                                color = if (isCurrent) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.62f),
                                fontSize = 17.sp,
                                lineHeight = 24.sp
                            )
                        }
                    }
                }
            }
        }

        // Subtle floating snap-back pill whenever user scrolls away from active lyric
        AnimatedVisibility(
            visible = isUserBrowsingLyrics && activeIndex >= 0 && payload?.isSynced == true,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .background(Color(0xDD111522))
                    .clickable {
                        isUserBrowsingLyrics = false
                        lyricsScope.launch {
                            val offsetPx = if (viewportHeightPx > 0) -(viewportHeightPx * 0.28f).toInt() else 0
                            listState.animateScrollToItem(activeIndex, scrollOffset = offsetPx)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuraIcon(AuraIconKind.Lyrics, tint = Color.White, size = 14.dp)
                Text("回到当前句", color = Color.White, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DirectQueueView(
    queue: List<CatalogTrack>,
    activeIndex: Int,
    isPlaying: Boolean,
    accentColor: Color,
    onSelectIndex: (Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(queue, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
            val isAct = idx == activeIndex
            val bmp = rememberTrackArtworkBitmap(track, maxDim = 180)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .auraHover()
                    .background(if (isAct) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
                    .clickable { onSelectIndex(idx) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                    if (isAct) LiveAudioWaveBars(isPlaying = isPlaying, color = accentColor, barCount = 3, height = 18.dp)
                    else Text("${idx + 1}", color = Color.White.copy(alpha = 0.70f), fontSize = 14.sp)
                }
                ArtworkThumb(bitmap = bmp, size = 54.dp, corner = 10.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun UpNextQueueView(
    queue: List<QueueTrack>,
    isPlaying: Boolean,
    accentColor: Color,
    onSelectQueueItem: (QueueTrack) -> Unit,
) {
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("当前音源未提供待播队列，可在「搜索发现」直接点歌", color = Color.White.copy(alpha = 0.60f), fontSize = 17.sp)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(queue, key = { idx, item -> "${item.queueId}_$idx" }) { idx, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .auraHover()
                    .background(if (item.isActive) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f))
                    .clickable { onSelectQueueItem(item) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                    if (item.isActive) LiveAudioWaveBars(isPlaying = isPlaying, color = accentColor, barCount = 3, height = 18.dp)
                    else Text("${idx + 1}", color = Color.White.copy(alpha = 0.70f), fontSize = 14.sp)
                }
                val remoteBmp = if (item.artwork == null && !item.artworkUri.isNullOrBlank()) {
                    rememberRemoteBitmap(item.artworkUri, maxDim = 200)
                } else null
                ArtworkThumb(bitmap = item.artwork ?: remoteBmp, size = 54.dp, corner = 10.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = if (item.isActive) Color.White else Color.White.copy(alpha = 0.92f),
                        fontSize = 17.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(item.subtitle, color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ============================================================================
// SCREEN 1: SEARCH & 4 CURATED DISCOVERY CHANNELS (Zero Christmas Spam!)
// ============================================================================

@Composable
private fun SearchDiscoverScreen(
    searchInput: String,
    onSearchInputChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    submittedSearch: String,
    isSearching: Boolean,
    searchResults: List<CatalogTrack>,
    discoveryChannel: Int,
    onSelectDiscoveryChannel: (Int) -> Unit,
    channelTracks: List<CatalogTrack>,
    hasTopTracks: Boolean,
    isLoadingChannel: Boolean,
    recentSearches: List<String>,
    isSpotifyConnected: Boolean,
    accentColor: Color,
    currentPlayingTitle: String,
    currentPlayingArtist: String,
    onPlayTrack: (CatalogTrack, List<CatalogTrack>) -> Unit,
    onAddToQueue: (CatalogTrack) -> Unit,

) {
    val channels = remember(hasTopTracks) {
        buildList {
            if (hasTopTracks) add(-1 to "我的常听")
            add(0 to "华语精选")
            add(1 to "欧美热单")
            add(2 to "日系 ACG")
            add(3 to "游戏原声")
        }
    }
    val quickTags = remember {
        listOf("周杰伦", "The Weeknd", "YOASOBI", "陈奕迅", "Taylor Swift", "米津玄师", "方大同", "Hans Zimmer")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(modifier = Modifier.width(240.dp)) {
                Text("搜索与发现", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isSpotifyConnected) "Spotify 个人曲库已连接 · 点选即听" else "搜索歌曲、专辑或歌手",
                    color = if (isSpotifyConnected) Color(0xFF4ADE80).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.62f),
                    fontSize = 11.sp
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                SearchField(
                    value = searchInput,
                    onValueChange = onSearchInputChange,
                    onSearch = { onSubmitSearch(searchInput) },
                    placeholder = { Text("输入歌名、歌手或专辑，如：周杰伦 晴天 / Blinding Lights") },
                    colors = SearchFieldDefaults.searchFieldColors(
                        textColor = Color.White,
                        backgroundColor = Color.White.copy(alpha = 0.11f),
                        focusedColor = Color.White.copy(alpha = 0.17f),
                        placeholderColor = Color.White.copy(alpha = 0.50f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .background(accentColor.copy(alpha = 0.90f))
                    .clickable { onSubmitSearch(searchInput) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AuraIcon(AuraIconKind.Search, tint = Color(0xFF0A0D16), size = 16.dp)
                Text("搜索", color = Color(0xFF0A0D16), fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        val chips = (recentSearches + quickTags).distinct().take(10)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(chips) { tag ->
                val active = submittedSearch.equals(tag, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(if (active) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f))
                        .clickable { onSubmitSearch(tag) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = tag,
                        color = if (active) Color.White else Color.White.copy(alpha = 0.84f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        val showingSearch = submittedSearch.isNotBlank()
        val list = if (showingSearch) searchResults else channelTracks

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showingSearch) {
                Text(
                    text = "「$submittedSearch」搜索结果 (${list.size})",
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 13.sp
                )
                Text(
                    text = "返回精选频道",
                    color = accentColor,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .clickable {
                            onSearchInputChange("")
                            onSubmitSearch("")
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            } else {
                // High-Taste Discovery Channels (+ Personal Top Tracks when Spotify connected)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color.Black.copy(alpha = 0.25f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    channels.forEach { (key, name) ->
                        val sel = discoveryChannel == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(
                                    when {
                                        sel && key == -1 -> Color(0xFF1DB954).copy(alpha = 0.34f)
                                        sel -> Color.White.copy(alpha = 0.22f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onSelectDiscoveryChannel(key) }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = name,
                                color = when {
                                    sel && key == -1 -> Color(0xFF86EFAC)
                                    sel -> Color.White
                                    else -> Color.White.copy(alpha = 0.64f)
                                },
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                Text(
                    text = when (discoveryChannel) {
                        -1 -> "基于你的 Spotify 听歌历史生成"
                        0 -> "空间高清直连"
                        else -> "Spotify 播放"
                    },
                    color = if (discoveryChannel == -1) Color(0xFF4ADE80).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.56f),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (isSearching || (!showingSearch && isLoadingChannel && list.isEmpty())) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 26.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (isSearching) "正在检索全网曲库..." else "正在加载精选频道...", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                }
            }
        } else if (list.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("没找到匹配曲目，换个关键词试试", color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 88.dp)
            ) {
                itemsIndexed(list, key = { idx, track -> "sr_${track.id}_$idx" }) { _, track ->
                    val artistMatch = currentPlayingArtist.isBlank() ||
                        track.artist.contains(currentPlayingArtist.substringBefore(",").trim(), ignoreCase = true) ||
                        currentPlayingArtist.contains(track.artist.substringBefore(",").trim(), ignoreCase = true)
                    TrackResultCard(
                        track = track,
                        isPlayingNow = currentPlayingTitle.isNotBlank() &&
                            currentPlayingTitle.equals(track.title, ignoreCase = true) &&
                            artistMatch,
                        canAddToQueue = isSpotifyConnected && !track.spotifyUri.isNullOrBlank(),
                        accentColor = accentColor,
                        onPlay = { onPlayTrack(track, list) },
                        onAddToQueue = { onAddToQueue(track) },

                    )
                }
            }
        }
    }
}

@Composable
private fun TrackResultCard(
    track: CatalogTrack,
    isPlayingNow: Boolean,
    canAddToQueue: Boolean,
    accentColor: Color,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,

) {
    val bmp = rememberTrackArtworkBitmap(track, maxDim = 240)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .auraSpatialCardHover(popScale = 1.028f)
            .background(if (isPlayingNow) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.075f))
            .clickable(onClick = onPlay)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ArtworkThumb(bitmap = bmp, size = 56.dp, corner = 12.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(formatDurationMs(track.durationMs), color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
                if (track.source == "Spotify") {
                    Text("Spotify", color = Color(0xFF4ADE80).copy(alpha = 0.80f), fontSize = 11.sp)
                }
            }
        }
        if (canAddToQueue) {
            GlassCircleButton(size = 34.dp, containerColor = Color.White.copy(alpha = 0.09f), onClick = onAddToQueue) {
                AuraIcon(AuraIconKind.Plus, tint = Color.White.copy(alpha = 0.88f), size = 15.dp)
            }
        }
    }
}

// ============================================================================
// SCREEN 2: PERSONAL SPOTIFY LIBRARY, CURATED PLAYLISTS & LIVE QUEUE
// ============================================================================

@Composable
private fun LibraryQueueScreen(
    state: NowPlayingState,
    spotifyAccount: SpotifyAccountState,
    isSpotifyInstalled: Boolean,
    localMusic: LocalMusicState,
    onPickLocalFolder: () -> Unit,
    onRescanLocalFolder: () -> Unit,
    onOpenLocalFolder: () -> Unit,
    onOpenBundledDemo: () -> Unit,
    auraFeaturedTracks: List<CatalogTrack>,
    onOpenDiscoveryChannel: (Int) -> Unit,
    onConnectSpotify: () -> Unit,
    onRefreshSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
    onOpenSpotifyByok: () -> Unit,
    playlistDetails: Map<String, SpotifyPlaylistDetail>,
    userPlaylistTracks: Map<String, List<CatalogTrack>>,
    isLoadingUserPlaylistTracks: Boolean,
    isLoadingMoreCollection: Boolean,
    openedCollection: OpenedCollection?,
    onOpenLikedSongs: () -> Unit,
    onOpenUserPlaylist: (SpotifyUserPlaylist) -> Unit,
    onOpenCuratedPlaylist: (SpotifyCuratedPlaylist) -> Unit,
    onCloseCollection: () -> Unit,
    onLoadMoreCollection: (OpenedCollection) -> Unit,
    onPlayPlaylistUri: (String, String) -> Unit,
    onPlayLikedSongs: () -> Unit,
    onPlayCollectionTrack: (CatalogTrack, List<CatalogTrack>, String?) -> Unit,
    onAddToQueue: (CatalogTrack) -> Unit,

    accentColor: Color,
    currentPlayingTitle: String,
    currentPlayingArtist: String,
    onSkipQueueItem: (QueueTrack) -> Unit,
) {
    // --- Drill-down Collection View (Liked Songs / Personal Playlist / Curated Playlist) ---
    if (openedCollection != null) {
        val headerTitle: String
        val headerSub: String
        val coverUrl: String?
        val isLikedHeader: Boolean
        val tracks: List<CatalogTrack>
        val totalExpected: Int
        val isLoadingTracks: Boolean
        val contextUri: String?

        when (openedCollection) {
            OpenedCollection.LikedSongs -> {
                headerTitle = "我喜欢的音乐"
                totalExpected = spotifyAccount.likedTotal.coerceAtLeast(spotifyAccount.likedSongs.size)
                headerSub = if (spotifyAccount.likedSongs.size < totalExpected) {
                    "你的 Spotify 红心收藏  ·  已加载 ${spotifyAccount.likedSongs.size} / $totalExpected 首"
                } else {
                    "你的 Spotify 红心收藏  ·  共 $totalExpected 首"
                }
                coverUrl = null
                isLikedHeader = true
                tracks = spotifyAccount.likedSongs
                isLoadingTracks = spotifyAccount.isLoadingLibrary && tracks.isEmpty()
                contextUri = null
            }
            is OpenedCollection.UserPlaylist -> {
                val pl = openedCollection.playlist
                headerTitle = pl.name
                val loaded = userPlaylistTracks[pl.id].orEmpty()
                totalExpected = pl.trackCount.coerceAtLeast(loaded.size)
                headerSub = listOf(
                    pl.ownerName.takeIf { it.isNotBlank() }?.let { "创建者 $it" },
                    if (loaded.isNotEmpty() && loaded.size < totalExpected) {
                        "已加载 ${loaded.size} / $totalExpected 首"
                    } else {
                        "$totalExpected 首歌曲"
                    }
                ).filterNotNull().joinToString("  ·  ")
                coverUrl = pl.coverUrl
                isLikedHeader = false
                tracks = loaded
                isLoadingTracks = isLoadingUserPlaylistTracks && loaded.isEmpty()
                contextUri = pl.uri
            }
            is OpenedCollection.CuratedPlaylist -> {
                val pl = openedCollection.playlist
                val detail = playlistDetails[pl.playlistId]
                headerTitle = detail?.name ?: pl.title
                totalExpected = detail?.tracks?.size ?: 0
                headerSub = "${pl.subtitle}  ·  $totalExpected 首精选曲目"
                coverUrl = detail?.coverUrl
                isLikedHeader = false
                tracks = detail?.tracks.orEmpty()
                isLoadingTracks = detail == null
                contextUri = "spotify:playlist:${pl.playlistId}"
            }
            OpenedCollection.LocalFolder -> {
                headerTitle = localMusic.folderDisplayName.ifBlank { "本地曲库" }
                totalExpected = localMusic.localTracks.size
                headerSub = if (localMusic.isScanning) "正在扫描本地音频..." else "本地文件夹  ·  共 $totalExpected 首 · 支持空间声场"
                coverUrl = localMusic.localTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
                isLikedHeader = false
                tracks = localMusic.localTracks
                isLoadingTracks = localMusic.isScanning && tracks.isEmpty()
                contextUri = null
            }
            OpenedCollection.BundledDemo -> {
                headerTitle = "星弦精选"
                totalExpected = localMusic.bundledTracks.size
                headerSub = "内置授权示范曲库  ·  共 $totalExpected 首 · 全程空间声场"
                coverUrl = localMusic.bundledTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
                isLikedHeader = false
                tracks = localMusic.bundledTracks
                isLoadingTracks = false
                contextUri = null
            }
        }

        val localList = openedCollection == OpenedCollection.LocalFolder || openedCollection == OpenedCollection.BundledDemo
        val coverBmp = rememberRemoteBitmap(coverUrl, maxDim = 420)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 22.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.11f))
                        .clickable(onClick = onCloseCollection)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.Back, size = 15.dp)
                    Text("返回曲库", color = Color.White, fontSize = 13.sp)
                }

                if (isLikedHeader) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFFEC4899)))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.HeartFilled, tint = Color.White, size = 24.dp)
                    }
                } else {
                    ArtworkThumb(bitmap = coverBmp, size = 54.dp, corner = 12.dp)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(headerTitle, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(headerSub, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color(0xFF1DB954))
                        .clickable {
                            if (localList) {
                                tracks.firstOrNull()?.let { onPlayCollectionTrack(it, tracks, null) }
                            } else if (contextUri != null) {
                                onPlayPlaylistUri(contextUri, headerTitle)
                            } else {
                                onPlayLikedSongs()
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    AuraIcon(AuraIconKind.Play, tint = Color(0xFF07140D), size = 14.dp)
                    Text(
                        text = if (localList) "播放全部" else if (spotifyAccount.isConnected) "立即播放" else "在 Spotify 播放",
                        color = Color(0xFF07140D),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            if (isLoadingTracks) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 26.dp)
                }
            } else if (tracks.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("这个歌单里暂时没有可播放曲目", color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    itemsIndexed(tracks, key = { idx, t -> "col_${t.id}_$idx" }) { _, t ->
                        val thumb = rememberTrackArtworkBitmap(t, maxDim = 160)
                        val isNowPlaying = currentPlayingTitle.isNotBlank() &&
                            currentPlayingTitle.equals(t.title, ignoreCase = true) &&
                            (currentPlayingArtist.isBlank() ||
                                t.artist.contains(currentPlayingArtist.substringBefore(",").trim(), ignoreCase = true) ||
                                currentPlayingArtist.contains(t.artist.substringBefore(",").trim(), ignoreCase = true))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .auraHover()
                                .background(if (isNowPlaying) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.065f))
                                .clickable { onPlayCollectionTrack(t, tracks, contextUri) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtworkThumb(bitmap = thumb, size = 42.dp, corner = 9.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, color = Color.White.copy(alpha = 0.60f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatDurationMs(t.durationMs), color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
                            if (spotifyAccount.isConnected && !t.spotifyUri.isNullOrBlank()) {
                                GlassCircleButton(size = 30.dp, onClick = { onAddToQueue(t) }) {
                                    AuraIcon(AuraIconKind.Plus, tint = Color.White.copy(alpha = 0.85f), size = 13.dp)
                                }
                            }
                        }
                    }

                    if (tracks.size < totalExpected && openedCollection !is OpenedCollection.CuratedPlaylist) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(100.dp))
                                        .auraHover()
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable(enabled = !isLoadingMoreCollection) {
                                            onLoadMoreCollection(openedCollection)
                                        }
                                        .padding(horizontal = 22.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AuraIcon(AuraIconKind.Refresh, tint = accentColor, size = 14.dp)
                                    Text(
                                        text = if (isLoadingMoreCollection) "正在加载更多..." else "继续加载更多（剩余 ${totalExpected - tracks.size} 首）",
                                        color = Color.White,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // --- Main Library & Queue Overview ---
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 96.dp)
    ) {
        // 1. Personal Spotify Account Banner (only surfaced when Spotify is installed or already connected)
        if (isSpotifyInstalled || spotifyAccount.isConnected) {
            item {
                SpotifyAccountBanner(
                    account = spotifyAccount,
                    accentColor = accentColor,
                    onConnect = onConnectSpotify,
                    onRefresh = onRefreshSpotify,
                    onDisconnect = onDisconnectSpotify,
                    onOpenByok = onOpenSpotifyByok
                )
            }
        } else {
            // Native Mainland-friendly Aura Featured Library Hero (zero Spotify/BYOK friction for judges!)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("空间发现", color = Color.White, fontSize = 20.sp)
                            Text("精选频道 · 支持连接 Spotify 或本地曲库", color = Color.White.copy(alpha = 0.56f), fontSize = 13.sp)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable(onClick = onConnectSpotify)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AuraIcon(AuraIconKind.User, tint = Color.White.copy(alpha = 0.85f), size = 14.dp)
                            Text("连接 Spotify", color = Color.White, fontSize = 13.sp)
                        }
                    }

                    val channelCards = listOf(
                        Triple(0, "华语精选", "周杰伦 · 陈奕迅 · 林俊杰"),
                        Triple(1, "欧美热单", "The Weeknd · Taylor Swift"),
                        Triple(2, "日系 ACG", "YOASOBI · 米津玄师 · Radwimps"),
                        Triple(3, "游戏与电影原声", "Hans Zimmer · 久石让 · 塞尔达")
                    )
                    val gradients = listOf(
                        0xFF4F46E5L to 0xFF7C3AEDL,
                        0xFF0EA5E9L to 0xFF2563EBL,
                        0xFFEC4899L to 0xFF8B5CF6L,
                        0xFF0F766EL to 0xFF14B8A6L
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        channelCards.forEachIndexed { idx, (chIdx, chTitle, chSub) ->
                            val (c1, c2) = gradients[idx]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .auraSpatialCardHover(popScale = 1.035f)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(c1).copy(alpha = 0.62f), Color(c2).copy(alpha = 0.46f))
                                        )
                                    )
                                    .clickable { onOpenDiscoveryChannel(chIdx) }
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.align(Alignment.BottomStart),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(chTitle, color = Color.White, fontSize = 17.sp, maxLines = 1)
                                    Text(chSub, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (auraFeaturedTracks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("精选推荐 · 点选即播", color = Color.White, fontSize = 17.sp)
                        val rows = auraFeaturedTracks.take(8).chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { track ->
                                        val art = rememberRemoteBitmap(track.artworkUrl, maxDim = 200)
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .auraHover()
                                                .background(Color.White.copy(alpha = 0.065f))
                                                .clickable { onPlayCollectionTrack(track, auraFeaturedTracks, null) }
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            ArtworkThumb(bitmap = art, size = 46.dp, corner = 11.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(track.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(track.artist, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local folder picker
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Local Folder Card (SAF ACTION_OPEN_DOCUMENT_TREE — zero storage permission popup!)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                            if (localMusic.localTracks.isNotEmpty()) onOpenLocalFolder()
                            else onPickLocalFolder()
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.Library, tint = Color.White, size = 20.dp)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("本地曲库", color = Color.White, fontSize = 17.sp, maxLines = 1)
                        Text(
                            text = when {
                                localMusic.isScanning -> "正在扫描音频文件..."
                                localMusic.localTracks.isNotEmpty() -> "${localMusic.folderDisplayName.ifBlank { "已选目录" }} · ${localMusic.localTracks.size} 首"
                                !localMusic.lastError.isNullOrBlank() -> localMusic.lastError
                                localMusic.folderTreeUri != null -> "${localMusic.folderDisplayName.ifBlank { "已选目录" }} · 暂无音频"
                                else -> "导入设备本地音乐，完整支持空间声场"
                            },
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (localMusic.folderTreeUri != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable(enabled = !localMusic.isScanning, onClick = onRescanLocalFolder)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("重新扫描", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable(onClick = onPickLocalFolder)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (localMusic.folderTreeUri != null) "换目录" else "选择文件夹",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                }

            }
        }

        // 1.6 Bundled Licensed Demo Collection Card (when bundled demo tracks are present in assets/demo_music/)
        if (localMusic.bundledTracks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .auraHover()
                        .background(
                            Brush.horizontalGradient(
                                listOf(accentColor.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f))
                            )
                        )
                        .clickable(onClick = onOpenBundledDemo)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.Soundstage, tint = Color.White, size = 20.dp)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("星弦精选", color = Color.White, fontSize = 17.sp)
                        Text(
                            text = "${localMusic.bundledTracks.size} 首内置授权曲目 · 全程体验空间声场",
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 11.sp
                        )
                    }
                    Text("查看全部", color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp)
                }
            }
        }

        // 2. When connected: Liked Songs Hero Card + Recently Played Horizontal Strip
        if (spotifyAccount.isConnected) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Liked Songs Hero Card
                    Box(
                        modifier = Modifier
                            .width(268.dp)
                            .height(146.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .auraSpatialCardHover(popScale = 1.036f)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF4F46E5).copy(alpha = 0.86f),
                                        Color(0xFF9333EA).copy(alpha = 0.78f),
                                        Color(0xFFEC4899).copy(alpha = 0.72f)
                                    )
                                )
                            )
                            .clickable(onClick = onOpenLikedSongs)
                            .padding(18.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .align(Alignment.TopStart),
                            contentAlignment = Alignment.Center
                        ) {
                            AuraIcon(AuraIconKind.HeartFilled, tint = Color.White, size = 19.dp)
                        }

                        GlassCircleButton(
                            size = 38.dp,
                            containerColor = Color.White.copy(alpha = 0.24f),
                            borderColor = Color.White.copy(alpha = 0.40f),
                            onClick = onPlayLikedSongs,
                            modifier = Modifier.align(Alignment.TopEnd)
                        ) {
                            AuraIcon(AuraIconKind.Play, tint = Color.White, size = 15.dp)
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomStart),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("我喜欢的音乐", color = Color.White, fontSize = 20.sp)
                            Text(
                                text = if (spotifyAccount.likedTotal > 0) "${spotifyAccount.likedTotal} 首红心收藏 · 点击浏览"
                                else if (spotifyAccount.isLoadingLibrary) "正在同步红心曲库..."
                                else "点击浏览红心收藏",
                                color = Color.White.copy(alpha = 0.86f),
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Recently Played Horizontal Strip
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("最近听过", color = Color.White, fontSize = 17.sp)
                        }

                        if (spotifyAccount.recentlyPlayed.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.05f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (spotifyAccount.isLoadingLibrary) "正在同步最近播放记录..." else "暂无最近播放记录",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 13.sp
                                )
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(end = 42.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalFadeEdge()
                            ) {
                                itemsIndexed(spotifyAccount.recentlyPlayed.take(12), key = { idx, track -> "rec_${track.id}_$idx" }) { _, track ->
                                    val art = rememberRemoteBitmap(track.artworkUrl, maxDim = 220)
                                    Row(
                                        modifier = Modifier
                                            .width(216.dp)
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .auraHover()
                                            .background(Color.White.copy(alpha = 0.075f))
                                            .clickable {
                                                onPlayCollectionTrack(track, spotifyAccount.recentlyPlayed, null)
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                                    ) {
                                        ArtworkThumb(bitmap = art, size = 76.dp, corner = 14.dp)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(track.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(track.artist, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Personal Spotify Playlists Horizontal Feathered Rail (eliminates lonely orphan row!)
            if (spotifyAccount.userPlaylists.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("我的个人歌单 (${spotifyAccount.userPlaylists.size})", color = Color.White, fontSize = 20.sp)
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(end = 42.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalFadeEdge()
                        ) {
                            itemsIndexed(spotifyAccount.userPlaylists.take(24), key = { idx, pl -> "upl_${pl.id}_$idx" }) { _, pl ->
                                val coverBmp = rememberRemoteBitmap(pl.coverUrl, maxDim = 320)
                                Box(
                                    modifier = Modifier
                                        .width(248.dp)
                                        .height(134.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .auraHover()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF1F2937), Color(0xFF111827))
                                            )
                                        )
                                        .clickable { onOpenUserPlaylist(pl) }
                                ) {
                                    if (coverBmp != null) {
                                        val img = remember(coverBmp) { coverBmp.asImageBitmap() }
                                        Image(
                                            bitmap = img,
                                            contentDescription = pl.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.72f }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to Color.Black.copy(alpha = 0.22f),
                                                        0.45f to Color.Black.copy(alpha = 0.34f),
                                                        1.0f to Color.Black.copy(alpha = 0.90f)
                                                    )
                                                )
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(pl.name, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${pl.trackCount} 首 · ${pl.ownerName.ifBlank { "Spotify" }}",
                                            color = Color.White.copy(alpha = 0.80f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    GlassCircleButton(
                                        size = 36.dp,
                                        containerColor = Color.White.copy(alpha = 0.22f),
                                        onClick = { onPlayPlaylistUri(pl.uri, pl.name) },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                                    ) {
                                        AuraIcon(AuraIconKind.Play, tint = Color.White, size = 14.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Official Spotify Curated Playlists (only when Spotify is installed or connected)
        if (isSpotifyInstalled || spotifyAccount.isConnected) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Spotify 精选歌单", color = Color.White, fontSize = 20.sp)
                    }

                val rows = MusicCatalogRepository.curatedPlaylists.chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowPls ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowPls.forEach { pl ->
                                val detail = playlistDetails[pl.playlistId]
                                val coverBmp = rememberRemoteBitmap(detail?.coverUrl, maxDim = 320)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(126.dp)
                                        .clip(RoundedCornerShape(24.dp))
                                        .auraSpatialCardHover(popScale = 1.042f)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(pl.accentHex).copy(alpha = 0.68f),
                                                    Color(pl.secondaryHex).copy(alpha = 0.54f)
                                                )
                                            )
                                        )
                                        .clickable { onOpenCuratedPlaylist(pl) }
                                ) {
                                    if (coverBmp != null) {
                                        val img = remember(coverBmp) { coverBmp.asImageBitmap() }
                                        Image(
                                            bitmap = img,
                                            contentDescription = pl.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.42f }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                                                )
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(pl.title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (detail != null) "${pl.subtitle} · ${detail.tracks.size}首" else pl.subtitle,
                                            color = Color.White.copy(alpha = 0.80f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    GlassCircleButton(
                                        size = 36.dp,
                                        containerColor = Color.White.copy(alpha = 0.22f),
                                        borderColor = Color.White.copy(alpha = 0.35f),
                                        onClick = { onPlayPlaylistUri("spotify:playlist:${pl.playlistId}", pl.title) },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                                    ) {
                                        AuraIcon(AuraIconKind.Play, tint = Color.White, size = 14.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 5. Current Live Spotify Queue (only shown when Spotify session has tracks)
        if (state.queue.isNotEmpty() || spotifyAccount.isConnected) {
            item {
                Text("当前播放队列 (${state.queue.size})", color = Color.White, fontSize = 20.sp)
            }
        }

        if (state.queue.isEmpty() && spotifyAccount.isConnected) {
            item {
                Text("点选上方任意歌单或单曲即可生成播放队列", color = Color.White.copy(alpha = 0.58f), fontSize = 13.sp)
            }
        } else if (state.queue.isNotEmpty()) {
            val paired = state.queue.chunked(2)
            items(paired) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { q ->
                        val remoteBmp = if (q.artwork == null && !q.artworkUri.isNullOrBlank()) {
                            rememberRemoteBitmap(q.artworkUri, maxDim = 200)
                        } else null
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .auraHover()
                                .background(if (q.isActive) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.065f))
                                .clickable { onSkipQueueItem(q) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkThumb(bitmap = q.artwork ?: remoteBmp, size = 46.dp, corner = 11.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(q.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(q.subtitle, color = Color.White.copy(alpha = 0.60f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (q.isActive) {
                                LiveAudioWaveBars(isPlaying = state.isPlaying, color = accentColor, barCount = 3, height = 14.dp)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SpotifyAccountBanner(
    account: SpotifyAccountState,
    accentColor: Color,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenByok: () -> Unit,
) {
    if (!account.isConnected) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF1DB954).copy(alpha = 0.22f),
                            Color(0xFF0F766E).copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.07f)
                        )
                    )
                )
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1DB954).copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                AuraIcon(AuraIconKind.User, tint = Color(0xFF4ADE80), size = 24.dp)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("连接你的 Spotify 个人账号", color = Color.White, fontSize = 17.sp)
                Text(
                    text = "同步个人歌单、红心喜欢与最近播放",
                    color = Color.White.copy(alpha = 0.74f),
                    fontSize = 13.sp,
                    maxLines = 2
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable(onClick = onOpenByok)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.KeySettings, tint = Color.White.copy(alpha = 0.88f), size = 14.dp)
                    Text(
                        text = if (account.customClientId.isNotBlank()) "已自定义配置" else "开发者设置",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 13.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color(0xFF1DB954))
                        .clickable(enabled = !account.isAuthenticating, onClick = onConnect)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    AuraIcon(AuraIconKind.Sparkles, tint = Color(0xFF06160D), size = 15.dp)
                    Text(
                        text = if (account.isAuthenticating) "等待授权..." else "立即连接 Spotify",
                        color = Color(0xFF06160D),
                        fontSize = 13.sp
                    )
                }
            }
        }
        return
    }

    val avatarBmp = rememberRemoteBitmap(account.profile?.avatarUrl, maxDim = 180)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.075f))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xFF1DB954).copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            if (avatarBmp != null) {
                val img = remember(avatarBmp) { avatarBmp.asImageBitmap() }
                Image(
                    bitmap = img,
                    contentDescription = "Spotify Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AuraIcon(AuraIconKind.User, tint = Color(0xFF4ADE80), size = 22.dp)
            }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = account.profile?.displayName ?: "Spotify 个人曲库",
                    color = Color.White,
                    fontSize = 17.sp
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399))
                    )
                    Text(
                        text = if (account.profile?.isPremium == true) "Spotify Premium" else "Spotify 已连接",
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.sp
                    )
                }
            }
            Text(
                text = if (account.isLoadingLibrary) "正在同步个人歌单、红心与最近播放..."
                else "${account.userPlaylists.size} 个个人歌单  ·  ${account.likedTotal} 首红心喜欢  ·  ${account.recentlyPlayed.size} 首最近播放",
                color = Color.White.copy(alpha = 0.66f),
                fontSize = 11.sp
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(enabled = !account.isLoadingLibrary, onClick = onRefresh)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuraIcon(AuraIconKind.Refresh, tint = accentColor, size = 14.dp)
            Text("同步曲库", color = Color.White, fontSize = 11.sp)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onOpenByok)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("开发者设置", color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.07f))
                .clickable(onClick = onDisconnect)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("断开", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
        }
    }
}

// ============================================================================
// SCREEN 3: SPATIAL MV CINEMA (With 100% Borderless Immersive Giant Screen Mode!)
// ============================================================================

@Composable
private fun VideoCinemaScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onMatchCurrentTrack: () -> Unit,
    currentTrackLabel: String?,
    hasNewTrackToSync: Boolean,
    mvItems: List<MusicVideoItem>,
    isLoadingList: Boolean,
    selectedMv: MusicVideoItem?,
    activeStream: ResolvedVideoStream?,
    isResolvingStream: Boolean,
    errorMessage: String?,
    isFullscreen: Boolean,
    isCinemaDimmed: Boolean,
    isInteractive: Boolean,
    volumeFraction: Float,
    onSetVolume: (Float) -> Unit,
    initialSeekMs: Long,
    onPositionChanged: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleCinemaDim: () -> Unit,
    biliAccount: BilibiliAccountState,
    onOpenBiliAccount: () -> Unit,
    onSelectQuality: (Int) -> Unit,
    onRetryCurrentMv: () -> Unit,
    accentColor: Color,
    onSelectMv: (MusicVideoItem) -> Unit,
    onVideoPlaybackStarted: () -> Unit,
    onBackToAudio: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = if (isFullscreen) 12.dp else 28.dp,
                end = if (isFullscreen) 12.dp else 28.dp,
                top = if (isFullscreen) 12.dp else 20.dp,
                bottom = if (isFullscreen) 12.dp else 22.dp
            )
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.11f))
                        .clickable(onClick = onBackToAudio)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.Back, tint = Color.White, size = 15.dp)
                    Text("回音频", color = Color.White, fontSize = 13.sp)
                }

                Box(modifier = Modifier.weight(1f)) {
                    SearchField(
                        value = query,
                        onValueChange = onQueryChange,
                        onSearch = { onSubmitSearch(query) },
                        placeholder = { Text("搜索哔哩哔哩 MV 或现场视频") },
                        colors = SearchFieldDefaults.searchFieldColors(
                            textColor = Color.White,
                            backgroundColor = Color.White.copy(alpha = 0.11f),
                            focusedColor = Color.White.copy(alpha = 0.17f),
                            placeholderColor = Color.White.copy(alpha = 0.50f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!currentTrackLabel.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(if (hasNewTrackToSync) accentColor.copy(alpha = 0.36f) else accentColor.copy(alpha = 0.24f))
                            .clickable(onClick = onMatchCurrentTrack)
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AuraIcon(AuraIconKind.Sparkles, tint = accentColor, size = 14.dp)
                        Text(
                            text = if (hasNewTrackToSync) "同步新歌" else "匹配当前",
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                // Optional Bilibili sign-in for the cinema
                if (SourcePolicy.bilibiliMvEnabled) {
                    val biliAvatar = rememberRemoteBitmap(biliAccount.avatarUrl, maxDim = 96)
                    Row(
                        modifier = Modifier
                            .widthIn(max = 176.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(
                                if (biliAccount.isConnected) Color(0xFFFB7299).copy(alpha = 0.24f)
                                else Color(0xFFFB7299).copy(alpha = 0.16f)
                            )
                            .clickable(onClick = onOpenBiliAccount)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (biliAccount.isConnected && biliAvatar != null) {
                            val img = remember(biliAvatar) { biliAvatar.asImageBitmap() }
                            Image(
                                bitmap = img,
                                contentDescription = "Bilibili Avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(18.dp).clip(CircleShape)
                            )
                        } else {
                            AuraIcon(AuraIconKind.User, tint = Color(0xFFFB7299), size = 14.dp)
                        }
                        Text(
                            text = if (biliAccount.isConnected) {
                                biliAccount.uname.ifBlank { "哔哩哔哩" }
                            } else "登录哔哩哔哩",
                            color = Color.White,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(
                            if (isCinemaDimmed) accentColor.copy(alpha = 0.32f)
                            else Color.White.copy(alpha = 0.11f)
                        )
                        .clickable(onClick = onToggleCinemaDim)
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.MoonDim, tint = Color.White, size = 14.dp)
                    Text(if (isCinemaDimmed) "已压暗" else "暗场", color = Color.White, fontSize = 13.sp)
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onToggleFullscreen)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.Fullscreen, tint = Color.White, size = 14.dp)
                    Text("巨幕", color = Color.White, fontSize = 13.sp)
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SpatialVideoTheater(
                stream = activeStream,
                isLoadingStream = isResolvingStream,
                errorMessage = errorMessage,
                accentColor = accentColor,
                isFullscreen = isFullscreen,
                isCinemaDimmed = isCinemaDimmed,
                isInteractive = isInteractive,
                initialSeekMs = initialSeekMs,
                volumeFraction = volumeFraction,
                onSetVolume = onSetVolume,
                onPositionChanged = onPositionChanged,
                onToggleFullscreen = onToggleFullscreen,
                onToggleCinemaDim = onToggleCinemaDim,
                onSelectQuality = onSelectQuality,
                onRetry = onRetryCurrentMv,
                onPlaybackStarted = onVideoPlaybackStarted,
                modifier = Modifier
                    .weight(if (isFullscreen) 1f else 0.67f)
                    .fillMaxHeight()
            )

            if (!isFullscreen) {
                Column(
                    modifier = Modifier
                        .weight(0.33f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.065f))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "MV 与现场源 (${mvItems.size})",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))

                    if (isLoadingList) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 22.dp)
                        }
                    } else if (mvItems.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("搜歌名或点「匹配当前」，再选择视频播放", color = Color.White.copy(alpha = 0.56f), fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(mvItems, key = { idx, item -> "mv_${item.id}_$idx" }) { _, item ->
                                val isSel = selectedMv?.id == item.id
                                val thumb = rememberRemoteBitmap(item.thumbnailUrl, maxDim = 320)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .auraHover()
                                        .background(if (isSel) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.055f))
                                        .clickable { onSelectMv(item) }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(98.dp)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF141824))
                                    ) {
                                        if (thumb != null) {
                                            val img = remember(thumb) { thumb.asImageBitmap() }
                                            Image(
                                                bitmap = img,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        if (item.durationText.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                            ) {
                                                Text(item.durationText, color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 17.sp
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = listOf(if (item.provider == "bilibili") "哔哩哔哩" else "Apple 预览", item.author, item.viewCountText)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            color = Color.White.copy(alpha = 0.58f),
                                            fontSize = 11.sp,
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
    }
}

// ============================================================================
// SHARED UI BUILDING BLOCKS
// ============================================================================

private fun Modifier.horizontalFadeEdge(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.horizontalGradient(
                0.0f to Color.Black,
                0.90f to Color.Black,
                1.0f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
internal fun SegmentedGlassChip(
    label: String,
    icon: AuraIconKind,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .auraHover()
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        AuraIcon(icon, tint = if (selected) Color.White else Color.White.copy(alpha = 0.58f), size = 14.dp)
        Text(text = label, color = if (selected) Color.White else Color.White.copy(alpha = 0.78f), fontSize = 15.sp)
    }
}

@Composable
private fun ArtworkThumb(
    bitmap: Bitmap?,
    size: Dp,
    corner: Dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(Color.White.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            val img = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AuraIcon(AuraIconKind.MusicNote, tint = Color.White.copy(alpha = 0.42f), size = size * 0.45f)
        }
    }
}

@Composable
private fun PermissionEmptyCard(onGrant: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuraIcon(AuraIconKind.MusicNote, tint = Color.White, size = 44.dp)
            Spacer(Modifier.height(16.dp))
            Text("开启媒体会话同步", color = Color.White, fontSize = 20.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = androidx.compose.ui.res.stringResource(com.taka.auravinyl.R.string.media_sync_hint, androidx.compose.ui.res.stringResource(com.taka.auravinyl.R.string.app_name)),
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 13.sp,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .background(Color.White)
                    .clickable(onClick = onGrant)
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                Text("立即授权", color = Color(0xFF0A0D16), fontSize = 13.sp)
            }
        }
    }
}

// ============================================================================
// APPLE VISION PRO STYLE SILENT MINI COVER WINDOW (340x340dp Pure Floating Art)
// ============================================================================

@Composable
private fun MiniCoverStage(
    title: String,
    artist: String,
    artwork: Bitmap?,
    palette: com.taka.auravinyl.media.AmbientPalette,
    isPlaying: Boolean,
    isIdle: Boolean,
    isInteractive: Boolean,
    showOverlay: Boolean,
    onShowOverlayChange: (Boolean) -> Unit,
    motionEnabled: Boolean,
    motionStream: ResolvedVideoStream?,
    progressFraction: Float,
    volumeFraction: Float,
    onSetVolume: (Float) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    isFloatingLyricsOpen: Boolean,
    onToggleFloatingLyrics: () -> Unit,
    onEnterImmersiveLightfield: () -> Unit = {},
    ambientScene: AmbientScene = AmbientScene.OFF,
    onExpand: () -> Unit,
) {
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(showOverlay, isPlaying, interactionTick) {
        if (showOverlay && isPlaying) {
            delay(4200)
            onShowOverlayChange(false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(32.dp))
            .background(palette.deepBase)
            .auraHover()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                interactionTick++
                onShowOverlayChange(!showOverlay)
            }
    ) {
        // 100% pure full-bleed album artwork (zero chrome when playing silently!)
        if (artwork != null) {
            val img = remember(artwork) { artwork.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(palette.primary.copy(alpha = 0.85f), palette.tertiary.copy(alpha = 0.65f), Color(0xFF0B1020))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                AuraIcon(AuraIconKind.MusicNote, tint = Color.White.copy(alpha = 0.82f), size = 72.dp)
            }
        }

        // Optional Motion Canvas video cover with pixel-exact 38dp corner alignment!
        if (motionEnabled && motionStream != null) {
            CanvasMotionCoverOverlay(
                stream = motionStream,
                isPlaying = isPlaying,
                isInteractive = isInteractive,
                cornerRadiusDp = 38.dp,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle glass rim reflection
        Box(
            modifier = Modifier
                .fillMaxSize()
        )

        // Subtle paused or active-ambient pill badge when overlay is hidden
        if (!showOverlay && (!isPlaying || ambientScene != AmbientScene.OFF)) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color.Black.copy(alpha = 0.54f))
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (ambientScene != AmbientScene.OFF) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399))
                    )
                    Text(
                        text = if (isPlaying) "${ambientScene.title} · 混音中" else "${ambientScene.title} · 专注中",
                        color = Color(0xFFD1FAE5),
                        fontSize = 11.sp
                    )
                } else {
                    AuraIcon(AuraIconKind.Pause, tint = Color.White.copy(alpha = 0.88f), size = 10.dp)
                    Text(if (isIdle) "轻点开唱" else "已暂停", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
                }
            }
        }

        // Whisper-thin luminous bottom progress hairline (stays silent & unobtrusive)
        if (!showOverlay && progressFraction > 0f && isPlaying) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0.02f, 1f))
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color.White.copy(alpha = 0.88f))
                )
            }
        }

        // Tap-to-reveal minimal translucent floating controls (auto-hides after 4.2s while playing)
        AnimatedVisibility(
            visible = showOverlay,
            enter = if (isInteractive) fadeIn(tween(180)) else EnterTransition.None,
            exit = if (isInteractive) fadeOut(tween(260)) else ExitTransition.None,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.70f),
                                Color.Black.copy(alpha = 0.44f),
                                Color.Black.copy(alpha = 0.82f)
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                // Top: Track info + Restore full spatial window button
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    GlassCircleButton(
                        size = 38.dp,
                        containerColor = palette.primary.copy(alpha = 0.34f),
                        borderColor = palette.accent.copy(alpha = 0.80f),
                        onClick = {
                            interactionTick++
                            onEnterImmersiveLightfield()
                        }
                    ) {
                        AuraIcon(AuraIconKind.MoonDim, tint = Color.White, size = 16.dp)
                    }
                    GlassCircleButton(
                        size = 38.dp,
                        containerColor = if (isFloatingLyricsOpen) palette.accent.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.18f),
                        borderColor = if (isFloatingLyricsOpen) palette.accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.34f),
                        onClick = {
                            interactionTick++
                            onToggleFloatingLyrics()
                        }
                    ) {
                        AuraIcon(AuraIconKind.DetachLyrics, tint = Color.White, size = 16.dp)
                    }
                    GlassCircleButton(
                        size = 38.dp,
                        containerColor = Color.White.copy(alpha = 0.20f),
                        borderColor = Color.White.copy(alpha = 0.36f),
                        onClick = onExpand
                    ) {
                        AuraIcon(AuraIconKind.ExpandWindow, tint = Color.White, size = 16.dp)
                    }
                }

                // Center: Clean transport trio
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(size = 44.dp, enabled = !isIdle, onClick = {
                        interactionTick++
                        onPrev()
                    }) {
                        AuraIcon(AuraIconKind.Previous, tint = Color.White, size = 19.dp)
                    }
                    GlassCircleButton(
                        size = 58.dp,
                        containerColor = Color.White.copy(alpha = 0.95f),
                        borderColor = Color.White,
                        onClick = {
                            interactionTick++
                            onTogglePlay()
                        }
                    ) {
                        AuraIcon(
                            if (isPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                            tint = Color(0xFF0A0D16),
                            size = 24.dp
                        )
                    }
                    GlassCircleButton(size = 44.dp, enabled = !isIdle, onClick = {
                        interactionTick++
                        onNext()
                    }) {
                        AuraIcon(AuraIconKind.Next, tint = Color.White, size = 19.dp)
                    }
                }

                // Bottom: Compact inline volume slider (tweak volume right in Mini Mode without expanding!)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuraIcon(AuraIconKind.Volume, tint = Color.White.copy(alpha = 0.78f), size = 15.dp)
                    Slider(
                        value = volumeFraction,
                        onValueChange = {
                            interactionTick++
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
            }
        }
    }
}

// ============================================================================
// BILIBILI ACCOUNT QR CODE LOGIN & 4K UNLOCK OVERLAY
// ============================================================================

@Composable
private fun BilibiliLoginOverlay(
    account: BilibiliAccountState,
    accentColor: Color,
    onRefreshQr: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset(z = 60.dp)
            .background(Color.Black.copy(alpha = 0.66f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xF2101524))
                .border(1.2.dp, Color(0xFFFB7299).copy(alpha = 0.45f), RoundedCornerShape(32.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFB7299))
                    )
                    Text("关联哔哩哔哩账号", color = Color.White, fontSize = 20.sp)
                }
                GlassCircleButton(size = 34.dp, onClick = onDismiss) {
                    AuraIcon(AuraIconKind.Close, tint = Color.White, size = 15.dp)
                }
            }

            if (account.isConnected && account.qrStatus != "waiting_scan" && account.qrStatus != "scanned_confirm") {
                val avatarBmp = rememberRemoteBitmap(account.avatarUrl, maxDim = 180)
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFB7299).copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        val img = remember(avatarBmp) { avatarBmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = "Bilibili Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AuraIcon(AuraIconKind.User, tint = Color(0xFFFB7299), size = 32.dp)
                    }
                }
                Text(account.uname.ifBlank { "B 站用户" }, color = Color.White, fontSize = 20.sp)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color(0xFFFB7299).copy(alpha = 0.24f))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = account.vipLabel.ifBlank { if (account.isVip) "大会员" else "已登录" },
                        color = Color(0xFFFFB4C8),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "支持多种画质的视频，可在播放时点击画质标签切换。",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onLogout)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text("退出账号", color = Color.White.copy(alpha = 0.84f), fontSize = 13.sp)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color(0xFFFB7299))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text("完成", color = Color.White, fontSize = 13.sp)
                    }
                }
            } else {
                Text(
                    text = "登录为可选操作。可用画质以视频与账号权限为准。",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = account.qrBitmap
                    if (bmp != null) {
                        val img = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = "Bilibili QR Code",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LiveAudioWaveBars(isPlaying = true, color = Color(0xFFFB7299), barCount = 5, height = 28.dp)
                    }
                }

                Text(
                    text = account.qrMessage.ifBlank { "请用手机哔哩哔哩 App 扫码登录" },
                    color = when (account.qrStatus) {
                        "scanned_confirm", "success" -> Color(0xFF4ADE80)
                        "expired", "error" -> Color(0xFFF87171)
                        else -> Color.White.copy(alpha = 0.86f)
                    },
                    fontSize = 13.sp
                )

                if (account.qrStatus == "expired" || account.qrStatus == "error") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color(0xFFFB7299))
                            .clickable(onClick = onRefreshQr)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AuraIcon(AuraIconKind.Refresh, tint = Color.White, size = 14.dp)
                        Text("刷新二维码", color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotifyByokOverlay(
    currentCustomId: String,
    accentColor: Color,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var inputId by remember(currentCustomId) { mutableStateOf(currentCustomId) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset(z = 60.dp)
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(Color(0xF20D1220))
                .border(1.2.dp, Color(0xFF1DB954).copy(alpha = 0.50f), RoundedCornerShape(32.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AuraIcon(AuraIconKind.KeySettings, tint = Color(0xFF4ADE80), size = 20.dp)
                    Text("Spotify 自定义 Client ID (BYOK)", color = Color.White, fontSize = 20.sp)
                }
                GlassCircleButton(size = 34.dp, onClick = onDismiss) {
                    AuraIcon(AuraIconKind.Close, tint = Color.White, size = 15.dp)
                }
            }

            Text(
                text = "免登录即可使用本地音乐、体验曲目与星云。如需连接个人 Spotify 曲库，可在此填写你自己的 Spotify Developer App Client ID（无需 Client Secret，采用安全 PKCE 授权）。",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Redirect URI：${SpotifyApiClient.REDIRECT_URI}",
                    color = accentColor.copy(alpha = 0.95f),
                    fontSize = 13.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                if (inputId.isEmpty()) {
                    Text(
                        text = if (SpotifyApiClient.DEFAULT_CLIENT_ID.isBlank()) {
                            "粘贴你的 32 位 Spotify Developer Client ID"
                        } else {
                            "粘贴 32 位 Spotify Client ID（留空则使用默认）"
                        },
                        color = Color.White.copy(alpha = 0.42f),
                        fontSize = 13.sp
                    )
                }
                BasicTextField(
                    value = inputId,
                    onValueChange = { inputId = it.trim() },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 13.sp),
                    cursorBrush = SolidColor(Color(0xFF4ADE80)),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentCustomId.isNotBlank() || inputId.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onSave("") }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (SpotifyApiClient.DEFAULT_CLIENT_ID.isBlank()) "清空" else "恢复默认",
                            color = Color.White.copy(alpha = 0.84f),
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color(0xFF1DB954))
                        .clickable { onSave(inputId) }
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                ) {
                    Text("保存配置", color = Color(0xFF06160D), fontSize = 13.sp, fontWeight = FontWeight.Normal)
                }
            }
        }
    }
}
