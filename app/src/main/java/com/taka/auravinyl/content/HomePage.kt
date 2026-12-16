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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.pico.spatial.ui.platform.ability.UpperLimbRenderMode
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.containers.OpenStageResult
import com.pico.spatial.ui.platform.containers.StageStyle
import com.pico.spatial.ui.platform.containers.WindowContainerScope
import com.taka.auravinyl.data.BilibiliAccountState
import com.taka.auravinyl.data.BilibiliAuthManager
import com.taka.auravinyl.data.CatalogTrack
import com.taka.auravinyl.data.LyricsPayload
import com.taka.auravinyl.data.MusicCatalogRepository
import com.taka.auravinyl.data.MusicVideoItem
import com.taka.auravinyl.data.RemoteImageCache
import com.taka.auravinyl.data.ResolvedVideoStream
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
import com.taka.auravinyl.media.DirectPlayerState
import com.taka.auravinyl.media.MediaBridge
import com.taka.auravinyl.media.NowPlayingState
import com.taka.auravinyl.media.QueueTrack
import com.taka.auravinyl.media.SpatialAudioEngine
import com.taka.auravinyl.platform.DebugBridge
import kotlinx.coroutines.delay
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
    val restoringFullWindowState = mutableStateOf(false)
    val motionCoverEnabledState = mutableStateOf(false)
    val bilingualEnabledState = mutableStateOf(true)
}

private sealed class OpenedCollection {
    data object LikedSongs : OpenedCollection()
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
    var restoringFullWindow by AuraWindowSessionState.restoringFullWindowState
    var miniShowOverlay by remember { mutableStateOf(false) }

    // Bilibili Account QR Login Dialog & preferred MV quality
    var showBiliDialog by remember { mutableStateOf(false) }
    var showSpotifyByokDialog by remember { mutableStateOf(false) }
    var preferredMvQn by remember { mutableIntStateOf(120) }

    // Shared Space multi-window & cinema passthrough dimming state
    val spatialNavigator = LocalSpatialNavigator.current
    val isFloatingLyricsOpen by SpatialPlaybackStateBus.isFloatingLyricsOpen.collectAsState()
    val isCinemaDimmed by SpatialPlaybackStateBus.isCinemaDimmed.collectAsState()
    val isSpotifyInstalled = remember(context) {
        runCatching { context.packageManager.getPackageInfo("com.spotify.music", 0); true }.getOrDefault(false)
    }

    // Motion Canvas cover art & Bilingual lyrics toggles
    var motionCoverEnabled by AuraWindowSessionState.motionCoverEnabledState
    var canvasStream by remember { mutableStateOf<ResolvedVideoStream?>(null) }
    var isLoadingCanvas by remember { mutableStateOf(false) }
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
    val activeTrackKey = "${if (isDirectMode) "D" else "S"}|${activeTitle.trim()}|${activeArtist.trim()}"

    fun showToast(msg: String) {
        toastText = msg
    }

    fun openMvForQuery(query: String, matchedKey: String = "") {
        val clean = query.trim()
        if (clean.isBlank()) return
        mvSearchInput = clean
        if (matchedKey.isNotBlank()) lastMvMatchedTrackKey = matchedKey
        activeTab = TAB_VIDEO
        scope.launch {
            isLoadingMvList = true
            mvError = null
            mvInitialSeekMs = 0L
            mvLivePositionMs = 0L
            val list = MusicCatalogRepository.searchMusicVideos(clean)
            mvItems = list
            isLoadingMvList = false
            val first = list.firstOrNull()
            if (first != null) {
                selectedMv = first
                isResolvingStream = true
                activeVideoStream = null
                val stream = MusicCatalogRepository.resolveVideoStream(first, preferredQn = preferredMvQn)
                isResolvingStream = false
                if (stream != null) {
                    activeVideoStream = stream
                } else {
                    mvError = "主源解析受限，请点右侧其他 MV 源"
                }
            } else {
                selectedMv = null
                activeVideoStream = null
                mvError = "未找到相关 MV，可以精简歌名再搜"
            }
        }
    }

    fun selectAndPlayMv(item: MusicVideoItem, qn: Int = preferredMvQn, preservePosition: Boolean = false) {
        val sameItem = selectedMv?.id == item.id
        val resumeAt = if (preservePosition && sameItem) mvLivePositionMs else 0L
        selectedMv = item
        preferredMvQn = qn
        mvInitialSeekMs = resumeAt
        if (!preservePosition || !sameItem) mvLivePositionMs = 0L
        scope.launch {
            isResolvingStream = true
            mvError = null
            activeVideoStream = null
            val stream = MusicCatalogRepository.resolveVideoStream(item, preferredQn = qn)
            isResolvingStream = false
            if (stream != null) {
                activeVideoStream = stream
            } else {
                mvError = "该源暂不可用，请重试或换一条 MV"
            }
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
     *    background via AudioManager media key / ACTION_MEDIA_BUTTON (ZERO 2D Activity window!)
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
            if (res == SpotifyConnectResult.Success) {
                showToast("后台静默播放：$title")
                return
            }

            // Level 2: Silently wake background SpotifyService (NO 2D window!) & wait for Connect device
            if (res == SpotifyConnectResult.NoActiveDevice) {
                showToast("正在后台静默唤醒 Spotify...")
                if (mediaBridge.hasSpotifySession()) {
                    mediaBridge.resumePlayback()
                } else {
                    mediaBridge.wakeSpotifyInBackgroundSilently()
                }
                for (attempt in 0 until 9) {
                    delay(450L)
                    mediaBridge.refreshSessions()
                    val retryRes = SpotifyApiClient.playViaConnect(
                        context = context,
                        trackUris = if (contextUri.isNullOrBlank()) trackUris else emptyList(),
                        contextUri = contextUri,
                        offsetUri = if (!contextUri.isNullOrBlank()) offsetUri else null
                    )
                    if (retryRes == SpotifyConnectResult.Success) {
                        showToast("后台静默播放：$title")
                        return
                    }
                }
            }
        }

        // Level 3: Fallback if OS force-stopped Spotify or guest mode
        mediaBridge.playSpotifyUriAndReturn("$fallbackUri:play")
        showToast("正在激活 Spotify 并切回空间界面：$title")
    }

    fun playCatalogTrackInSpace(
        track: CatalogTrack,
        queue: List<CatalogTrack>,
        contextUri: String? = null,
    ) {
        val spUri = track.spotifyUri
        val canUseSpotifyBackend = !spUri.isNullOrBlank() &&
            spUri.startsWith("spotify:track:") &&
            (spotifyAccount.isConnected || isSpotifyInstalled)
        if (canUseSpotifyBackend) {
            directEngine.deactivate()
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
            scope.launch {
                dispatchSpotifySilently(
                    trackUris = queueUris,
                    contextUri = contextUri,
                    offsetUri = spUri,
                    fallbackUri = spUri,
                    title = track.title,
                    artist = track.artist
                )
            }
            activeTab = TAB_NOW_PLAYING
            return
        }
        directEngine.playTrack(track, queue)
        showToast("空间直连正在加载：${track.title}")
        activeTab = TAB_NOW_PLAYING
    }

    fun playSpotifyContextSmart(playlistUri: String, title: String) {
        if (!spotifyAccount.isConnected && !isSpotifyInstalled) {
            // Guest / judge headset without Spotify: fall back gracefully to direct spatial audio
            val fallbackTracks = MusicCatalogRepository.curatedPlaylists
                .firstOrNull { playlistUri.contains(it.playlistId) }
                ?.let { playlistDetails[it.playlistId]?.tracks }
                .orEmpty()
                .ifEmpty { channelTracks[0].orEmpty() }
            if (fallbackTracks.isNotEmpty()) {
                directEngine.playTrack(fallbackTracks.first(), fallbackTracks)
                showToast("空间直连开播：$title")
                activeTab = TAB_NOW_PLAYING
                return
            }
        }
        directEngine.deactivate()
        scope.launch {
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
            showToast("已收起独立悬浮歌词窗")
        } else {
            runCatching {
                spatialNavigator.openWindowContainer(
                    SpatialPlaybackStateBus.FLOATING_LYRICS_WINDOW_ID,
                    "floating_lyrics",
                    Bundle()
                )
                showToast("已拆出独立悬浮歌词窗 · 可自由拖放至空间任意位置")
            }.onFailure { e ->
                android.util.Log.w("AuraSpatial", "openWindowContainer failed", e)
                showToast("拆出悬浮歌词窗失败，请重试")
            }
        }
    }

    fun toggleCinemaDimming(forceTarget: Boolean? = null) {
        val target = forceTarget ?: !SpatialPlaybackStateBus.isCinemaDimmed.value
        if (target == SpatialPlaybackStateBus.isCinemaDimmed.value) return
        scope.launch {
            if (target) {
                val res = runCatching {
                    spatialNavigator.openStage(
                        SpatialPlaybackStateBus.CINEMA_DIM_STAGE_ID,
                        StageStyle.Mixed,
                        Bundle(),
                        UpperLimbRenderMode.Default
                    )
                }.onFailure { e ->
                    android.util.Log.w("AuraSpatial", "openStage cinema dim failed", e)
                }.getOrNull()
                android.util.Log.i("AuraSpatial", "openStage cinema dim result=$res")
                SpatialPlaybackStateBus.setCinemaDimmed(true)
                showToast(
                    if (res is OpenStageResult.Allowed) "已开启空间影院暗场"
                    else "已开启沉浸暗场模式"
                )
            } else {
                runCatching { spatialNavigator.closeStage() }
                    .onFailure { e -> android.util.Log.w("AuraSpatial", "closeStage failed", e) }
                SpatialPlaybackStateBus.setCinemaDimmed(false)
                showToast("已恢复明亮空间透视")
            }
        }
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
            activeTab = idx.coerceIn(0, 3)
        }
        DebugBridge.onSelectSubPanel = { idx -> nowPlayingRightPanel = idx.coerceIn(0, 1) }
        DebugBridge.onSearchQuery = { q ->
            activeTab = TAB_SEARCH
            performTrackSearch(q)
        }
        DebugBridge.onOpenMv = {
            val q = listOf(activeTitle, activeArtist)
                .filter { it.isNotBlank() && it != "等待播放曲目" }
                .joinToString(" ")
                .ifBlank { "周杰伦 晴天" }
            openMvForQuery(q)
        }
        DebugBridge.onToggleMotion = { motionCoverEnabled = !motionCoverEnabled }
        DebugBridge.onToggleBilingual = { bilingualEnabled = !bilingualEnabled }
        DebugBridge.onToggleMvFullscreen = { isMvFullscreen = !isMvFullscreen }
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
            if (show) {
                showBiliDialog = true
                if (!biliAccount.isConnected) {
                    BilibiliAuthManager.startQrLogin(context) {
                        scope.launch {
                            showBiliDialog = false
                            showToast("B 站已登录，正在无缝升级当前 MV 画质...")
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
        DebugBridge.onDumpState = {
            "tab=$activeTab mini=$isMiniMode miniOverlay=$miniShowOverlay mvFull=$isMvFullscreen biliDlg=$showBiliDialog " +
                "floatingLyrics=${SpatialPlaybackStateBus.isFloatingLyricsOpen.value} cinemaDim=${SpatialPlaybackStateBus.isCinemaDimmed.value} " +
                "byokDlg=$showSpotifyByokDialog webApiLiked=$webApiLiked lyrics=${lyricsPayload?.lines?.size ?: 0}(synced=${lyricsPayload?.isSynced}) " +
                "pos=${livePositionMs}ms dur=${activeDurationMs}ms view=${view.width}x${view.height}"
        }
        val focusListener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) mediaBridge.refreshInteractiveState()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            runCatching { view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener) }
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
        SpotifyApiClient.init(context)
        BilibiliAuthManager.init(context)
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

    // Video tab entry auto-match (do NOT auto-start Spotify uninvited when leaving MV!)
    LaunchedEffect(activeTab) {
        if (activeTab != TAB_VIDEO) {
            isMvFullscreen = false
        } else if (mvItems.isEmpty() && !isLoadingMvList) {
            val defaultQuery = listOf(activeTitle, activeArtist)
                .filter { it.isNotBlank() && it != "等待播放曲目" }
                .joinToString(" ")
                .ifBlank { "周杰伦 晴天" }
            openMvForQuery(defaultQuery, matchedKey = activeTrackKey)
        }
    }

    // Position ticker (always syncs initial/updated position immediately; halts loop when headset sleeps!)
    LaunchedEffect(isInteractive, isDirectMode, directState.positionMs, mediaState.isPlaying, mediaState.basePositionMs, mediaState.lastPositionUpdateElapsedMs) {
        if (!isDraggingSeek) {
            livePositionMs = if (isDirectMode) directState.positionMs else mediaState.currentPositionMs()
        }
        if (!isInteractive) return@LaunchedEffect
        while (true) {
            if (!mediaBridge.refreshInteractiveState()) break
            if (!isDraggingSeek) {
                livePositionMs = if (isDirectMode) directState.positionMs else mediaState.currentPositionMs()
            }
            delay(if (activeIsPlaying) 220L else 1200L)
        }
    }

    // Sync real Spotify Web API Liked status whenever track changes
    LaunchedEffect(activeTrackKey, mediaState.mediaId, spotifyAccount.isConnected, isDirectMode) {
        webApiLiked = null
        val spId = mediaState.mediaId.takeIf { !isDirectMode && it.contains("track:") }
        if (spotifyAccount.isConnected && spId != null) {
            webApiLiked = SpotifyApiClient.checkTrackSaved(context, spId)
        }
    }

    LaunchedEffect(directState.artwork) {
        directState.artwork?.let { bmp -> mediaBridge.updatePaletteFromBitmap(bmp) }
    }

    // Load Motion Canvas stream whenever track changes and Canvas mode is turned on
    LaunchedEffect(activeTrackKey, motionCoverEnabled) {
        if (!motionCoverEnabled || activeTitle.isBlank() || activeTitle == "等待播放曲目") {
            canvasStream = null
            isLoadingCanvas = false
            return@LaunchedEffect
        }
        isLoadingCanvas = true
        canvasStream = null
        val resolved = MusicCatalogRepository.resolveCanvasVideoStream(activeTitle, activeArtist)
        canvasStream = resolved
        isLoadingCanvas = false
        if (resolved != null) {
            showToast("已匹配官方 MV 动态画面")
        } else {
            showToast("该曲暂无官方 MV · 已启用 3D 空间光影动效")
        }
    }

    // Upgrade artwork + fetch clean synced lyrics (decoupled from bilingualEnabled so toggling "译" NEVER flashes loading!)
    LaunchedEffect(activeTrackKey, mediaState.hasActiveSession, isDirectMode) {
        if ((!isDirectMode && !mediaState.hasActiveSession) || activeTitle.isBlank() || activeTitle == "等待播放曲目") {
            highResArtwork = null
            lyricsPayload = null
            return@LaunchedEffect
        }
        if (!isDirectMode) {
            launch {
                val spUrl = mediaState.highResArtworkUrl
                val spBmp = if (!spUrl.isNullOrBlank()) RemoteImageCache.load(spUrl, maxDim = 900) else null
                if (spBmp != null) {
                    highResArtwork = spBmp
                    mediaBridge.updatePaletteFromBitmap(spBmp)
                } else {
                    val appleUrl = MusicCatalogRepository.lookupHighResArtworkUrl(activeTitle, activeArtist, activeAlbum)
                    if (!appleUrl.isNullOrBlank()) {
                        val bmp = RemoteImageCache.load(appleUrl, maxDim = 900)
                        if (bmp != null) {
                            highResArtwork = bmp
                            mediaBridge.updatePaletteFromBitmap(bmp)
                        }
                    }
                }
            }
        }
        launch {
            isLoadingLyrics = true
            val base = MusicCatalogRepository.fetchLyrics(
                trackKey = activeTrackKey,
                title = activeTitle,
                artist = activeArtist,
                album = activeAlbum,
                durationMs = activeDurationMs
            )
            lyricsPayload = base
            isLoadingLyrics = false
            if (bilingualEnabled && base.lines.isNotEmpty()) {
                val translatedLines = MusicCatalogRepository.translateLyricsToChinese(activeTrackKey, base.lines)
                if (lyricsPayload?.trackKey == activeTrackKey) {
                    lyricsPayload = base.copy(lines = translatedLines)
                }
            }
        }
    }

    // Lazily translate already-loaded lyrics when user turns "译" ON (zero reload / zero flicker!)
    LaunchedEffect(bilingualEnabled, lyricsPayload?.trackKey) {
        val cur = lyricsPayload ?: return@LaunchedEffect
        if (!bilingualEnabled || cur.lines.isEmpty()) return@LaunchedEffect
        if (cur.lines.any { !it.translation.isNullOrBlank() }) return@LaunchedEffect
        val translatedLines = MusicCatalogRepository.translateLyricsToChinese(cur.trackKey, cur.lines)
        if (lyricsPayload?.trackKey == cur.trackKey) {
            lyricsPayload = cur.copy(lines = translatedLines)
        }
    }

    val quickStartTracks = remember(
        spotifyAccount.isConnected,
        spotifyAccount.recentlyPlayed,
        spotifyAccount.topTracks,
        spotifyAccount.likedSongs,
        channelTracks[0]
    ) {
        if (spotifyAccount.isConnected) {
            spotifyAccount.recentlyPlayed
                .ifEmpty { spotifyAccount.topTracks }
                .ifEmpty { spotifyAccount.likedSongs }
                .ifEmpty { channelTracks[0].orEmpty() }
        } else {
            channelTracks[0].orEmpty()
        }
    }

    val isIdleNowPlaying = !isDirectMode &&
        (!mediaState.hasActiveSession || activeTitle.isBlank() || activeTitle == "等待播放曲目")

    val idlePreviewArtwork = if (isIdleNowPlaying) {
        val firstTrack = quickStartTracks.firstOrNull()
        if (firstTrack != null) rememberTrackArtworkBitmap(firstTrack, maxDim = 640) else null
    } else null

    LaunchedEffect(idlePreviewArtwork, isIdleNowPlaying) {
        if (isIdleNowPlaying && idlePreviewArtwork != null) {
            mediaBridge.updatePaletteFromBitmap(idlePreviewArtwork)
        }
    }

    val displayArtwork = when {
        isDirectMode -> directState.artwork
        isIdleNowPlaying -> idlePreviewArtwork ?: mediaState.artwork
        else -> highResArtwork ?: mediaState.artwork
    }
    val accentColor by animateColorAsState(mediaState.palette.accent, tween(900), label = "uiAccent")

    // Sync real-time snapshot & transport actions to Shared Space Floating Lyrics Window
    LaunchedEffect(
        activeTrackKey,
        activeTitle,
        activeArtist,
        displayArtwork,
        mediaState.palette,
        activeIsPlaying,
        isIdleNowPlaying,
        livePositionMs,
        activeDurationMs,
        lyricsPayload,
        isLoadingLyrics,
        bilingualEnabled,
        isCinemaDimmed
    ) {
        SpatialPlaybackStateBus.publish(
            SpatialNowPlayingSnapshot(
                trackKey = activeTrackKey,
                title = activeTitle.ifBlank { quickStartTracks.firstOrNull()?.title ?: "Aura Music" },
                artist = activeArtist.ifBlank { quickStartTracks.firstOrNull()?.artist ?: mediaState.sourceName },
                artwork = displayArtwork,
                palette = mediaState.palette,
                isPlaying = activeIsPlaying,
                isIdle = isIdleNowPlaying,
                livePositionMs = livePositionMs,
                durationMs = activeDurationMs,
                lyricsPayload = lyricsPayload,
                isLoadingLyrics = isLoadingLyrics,
                bilingualEnabled = bilingualEnabled,
                isCinemaDimmed = isCinemaDimmed,
            )
        )
    }

    DisposableEffect(isDirectMode, isIdleNowPlaying, quickStartTracks) {
        SpatialPlaybackStateBus.onTogglePlay = {
            when {
                isDirectMode -> directEngine.togglePlayPause()
                isIdleNowPlaying && quickStartTracks.isNotEmpty() -> {
                    playCatalogTrackInSpace(quickStartTracks.first(), quickStartTracks)
                }
                else -> mediaBridge.togglePlayPause()
            }
        }
        SpatialPlaybackStateBus.onPrev = {
            if (isDirectMode) directEngine.skipPrevious() else mediaBridge.skipPrevious()
        }
        SpatialPlaybackStateBus.onNext = {
            if (isDirectMode) directEngine.skipNext() else mediaBridge.skipNext()
        }
        SpatialPlaybackStateBus.onToggleBilingual = {
            bilingualEnabled = !bilingualEnabled
        }
        onDispose {}
    }

    // --- PICO Spatial Top Floating TabBar Ornament (hidden in silent Mini Cover Mode) ---
    if (!isMiniMode) {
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
            item(
                selected = activeTab == TAB_VIDEO,
                onClick = { activeTab = TAB_VIDEO },
                mainContent = {
                    AuraIcon(
                        AuraIconKind.Video,
                        tint = if (activeTab == TAB_VIDEO) Color.White else Color.White.copy(alpha = 0.68f),
                        size = 20.dp
                    )
                },
                supportContent = { Text("MV 影院") }
            )
        }
    }

    // --- PICO Spatial Bottom Floating Mini-Player Toolbar ---
    // Only shown on Search & Library tabs (NEVER on Now Playing or MV Cinema so two play buttons never fight!)
    if (!isMiniMode && !isMvFullscreen && activeTab != TAB_NOW_PLAYING && activeTab != TAB_VIDEO) {
        Toolbar(cornerSize = 32.dp) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .auraHover()
                        .clickable { activeTab = TAB_NOW_PLAYING }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtworkThumb(bitmap = displayArtwork, size = 40.dp, corner = 10.dp)
                    Column(modifier = Modifier.width(190.dp)) {
                        Text(
                            text = activeTitle.ifBlank { "Aura Music" },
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

    // --- Main Spatial Window Canvas (Dynamically Resizes Between 1180x660 Full & 340x340 Vision Pro Mini Cover!) ---
    val windowSizeModifier = when {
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
            .clip(RoundedCornerShape(if (isMiniMode) 38.dp else 34.dp))
    ) {
        if (isMiniMode) {
            MiniCoverStage(
                title = activeTitle.ifBlank { quickStartTracks.firstOrNull()?.title ?: "Aura Music" },
                artist = activeArtist.ifBlank { quickStartTracks.firstOrNull()?.artist ?: mediaState.sourceName },
                artwork = displayArtwork,
                palette = mediaState.palette,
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
                onExpand = {
                    miniShowOverlay = false
                    isMiniMode = false
                    restoringFullWindow = true
                }
            )
            return@Box
        }

        LiquidMeshAuroraBackdrop(
            palette = mediaState.palette,
            isPlaying = activeIsPlaying,
            dimForVideo = activeTab == TAB_VIDEO,
            theaterDark = (activeTab == TAB_VIDEO && isMvFullscreen) || isCinemaDimmed,
            isInteractive = isInteractive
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
                    shape = RoundedCornerShape(34.dp)
                )
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when (activeTab) {
                TAB_NOW_PLAYING -> NowPlayingScreen(
                    mediaState = mediaState,
                    directState = directState,
                    spotifyAccount = spotifyAccount,
                    quickStartTracks = quickStartTracks,
                    isIdleNowPlaying = isIdleNowPlaying,
                    activeTitle = activeTitle,
                    activeArtist = activeArtist,
                    activeAlbum = activeAlbum,
                    activeDurationMs = activeDurationMs,
                    activeIsPlaying = activeIsPlaying,
                    isInteractive = isInteractive,
                    activeTrackKey = activeTrackKey,
                    isTrackLiked = webApiLiked ?: mediaState.isLiked,
                    canToggleLike = !isIdleNowPlaying && (mediaState.likeAction != null || (spotifyAccount.isConnected && mediaState.mediaId.contains("track:"))),
                    displayArtwork = displayArtwork,
                    motionCoverEnabled = motionCoverEnabled,
                    isLoadingCanvas = isLoadingCanvas,
                    canvasStream = canvasStream,
                    onToggleMotionCover = {
                        motionCoverEnabled = !motionCoverEnabled
                        showToast(if (motionCoverEnabled) "已开启 3D 动态视频封面" else "已切回超清静态封面")
                    },
                    bilingualEnabled = bilingualEnabled,
                    onToggleBilingual = {
                        bilingualEnabled = !bilingualEnabled
                        showToast(if (bilingualEnabled) "已开启双语歌词翻译" else "已切回纯原版歌词")
                    },
                    isFloatingLyricsOpen = isFloatingLyricsOpen,
                    onToggleFloatingLyrics = { toggleFloatingLyricsWindow() },
                    isCinemaDimmed = isCinemaDimmed,
                    onToggleCinemaDim = { toggleCinemaDimming() },
                    livePositionMs = livePositionMs,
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
                    lyricsPayload = lyricsPayload,
                    isLoadingLyrics = isLoadingLyrics,
                    accentColor = accentColor,
                    onTogglePlay = {
                        when {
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
                        val spId = mediaState.mediaId.takeIf { it.contains("track:") }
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
                        showToast("已切换：${q.title}")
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
                    onWatchMv = {
                        val q = listOf(activeTitle, activeArtist)
                            .filter { it.isNotBlank() && it != "等待播放曲目" }
                            .joinToString(" ")
                            .ifBlank { quickStartTracks.firstOrNull()?.let { "${it.title} ${it.artist}" } ?: "周杰伦 晴天" }
                        openMvForQuery(q, matchedKey = activeTrackKey)
                    },
                    onOpenSearch = { activeTab = TAB_SEARCH },
                    onSwitchBackToSpotify = {
                        directEngine.deactivate()
                        mediaBridge.resumePlayback()
                        showToast("已切回 Spotify 队列")
                    },
                    onGrantPermission = { mediaBridge.openNotificationListenerSettings() },
                    onCycleSource = { mediaBridge.cycleSource() },
                    onEnterMiniMode = {
                        isMvFullscreen = false
                        isMiniMode = true
                    },
                    onToggleShuffle = {
                        if (mediaBridge.toggleShuffle()) {
                            showToast(mediaState.shuffleAction?.name ?: "已切换随机播放")
                        } else {
                            showToast("请先播放 Spotify 曲目后再切换随机")
                        }
                    },
                    onToggleRepeat = {
                        if (mediaBridge.toggleRepeat()) {
                            showToast(mediaState.repeatLabel.ifBlank { "已切换循环模式" })
                        } else {
                            showToast("请先播放 Spotify 曲目后再切换循环")
                        }
                    },
                    onStartRadio = {
                        if (mediaBridge.startRadio()) {
                            showToast("已开启 Spotify 相似曲目电台")
                        } else {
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
                    onWatchTrackMv = { track -> openMvForQuery("${track.title} ${track.artist}") }
                )

                TAB_LIBRARY -> LibraryQueueScreen(
                    state = mediaState,
                    spotifyAccount = spotifyAccount,
                    onConnectSpotify = {
                        if (!SpotifyApiClient.hasUsableClientId(context)) {
                            showSpotifyByokDialog = true
                            showToast("请先配置你的 Spotify Client ID（PKCE 安全授权）")
                        } else {
                            SpotifyApiClient.startLogin(context)
                            showToast("正在打开 Spotify 授权页...")
                        }
                    },
                    onRefreshSpotify = {
                        scope.launch {
                            SpotifyApiClient.refreshPersonalLibrary(context)
                            showToast("已同步你的 Spotify 个人曲库")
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
                                        if (added > 0) showToast("已继续加载 $added 首红心曲目")
                                    }
                                    is OpenedCollection.UserPlaylist -> {
                                        val updated = SpotifyApiClient.loadMorePlaylistTracks(context, col.playlist.id)
                                        userPlaylistTracks[col.playlist.id] = updated
                                    }
                                    is OpenedCollection.CuratedPlaylist -> Unit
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
                    onWatchTrackMv = { track -> openMvForQuery("${track.title} ${track.artist}") },
                    accentColor = accentColor,
                    currentPlayingTitle = activeTitle,
                    currentPlayingArtist = activeArtist,
                    onSkipQueueItem = { q ->
                        directEngine.deactivate()
                        mediaBridge.skipToQueueItem(q.queueId)
                        showToast("已切换：${q.title}")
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
                            .ifBlank { "周杰伦 晴天" }
                        openMvForQuery(q, matchedKey = activeTrackKey)
                    },
                    currentTrackLabel = activeTitle.takeIf { it.isNotBlank() && it != "等待播放曲目" },
                    hasNewTrackToSync = !isIdleNowPlaying && lastMvMatchedTrackKey.isNotBlank() && lastMvMatchedTrackKey != activeTrackKey,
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
                        showBiliDialog = true
                        if (!biliAccount.isConnected) {
                            BilibiliAuthManager.startQrLogin(context) {
                                scope.launch {
                                    showBiliDialog = false
                                    showToast("B 站已登录，正在无缝升级当前 MV 画质...")
                                    selectedMv?.let { selectAndPlayMv(it, qn = 120, preservePosition = true) }
                                }
                            }
                        }
                    },
                    onSelectQuality = { qn ->
                        selectedMv?.let {
                            showToast("正在无损切换清晰度...")
                            selectAndPlayMv(it, qn = qn, preservePosition = true)
                        }
                    },
                    onRetryCurrentMv = {
                        selectedMv?.let {
                            MusicCatalogRepository.clearVideoStreamCache()
                            selectAndPlayMv(it, qn = preferredMvQn, preservePosition = true)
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

        // Bilibili Account QR Login / VIP Status Modal Overlay
        if (showBiliDialog) {
            BilibiliLoginOverlay(
                account = biliAccount,
                accentColor = accentColor,
                onRefreshQr = {
                    BilibiliAuthManager.startQrLogin(context) {
                        scope.launch {
                            showBiliDialog = false
                            showToast("B 站已登录，正在为你解锁 1080P+/4K 画质")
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

        // Subtle floating status toast
        AnimatedVisibility(
            visible = toastText.isNotBlank(),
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
                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(100.dp))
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
    activeTrackKey: String,
    isTrackLiked: Boolean,
    canToggleLike: Boolean,
    displayArtwork: Bitmap?,
    motionCoverEnabled: Boolean,
    isLoadingCanvas: Boolean,
    canvasStream: ResolvedVideoStream?,
    onToggleMotionCover: () -> Unit,
    bilingualEnabled: Boolean,
    onToggleBilingual: () -> Unit,
    isFloatingLyricsOpen: Boolean,
    onToggleFloatingLyrics: () -> Unit,
    isCinemaDimmed: Boolean,
    onToggleCinemaDim: () -> Unit,
    livePositionMs: Long,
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
    onWatchMv: () -> Unit,
    onOpenSearch: () -> Unit,
    onSwitchBackToSpotify: () -> Unit,
    onGrantPermission: () -> Unit,
    onCycleSource: () -> Unit,
    onEnterMiniMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onStartRadio: () -> Unit,
    onSetVolume: (Float) -> Unit,
) {
    val isDirect = directState.isActive
    val queueCount = if (isDirect) directState.queue.size else mediaState.queue.size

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 200.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(100.dp))
                        .clickable {
                            when {
                                !mediaState.hasListenerPermission && !isDirect -> onGrantPermission()
                                isDirect -> onSwitchBackToSpotify()
                                else -> onCycleSource()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    directState.isLoading -> Color(0xFFFBBF24)
                                    activeIsPlaying -> Color(0xFF34D399)
                                    !mediaState.hasListenerPermission -> Color(0xFF60A5FA)
                                    else -> Color.White.copy(alpha = 0.45f)
                                }
                            )
                    )
                    Text(
                        text = when {
                            isDirect && directState.isLoading -> "加载高清音轨..."
                            isDirect -> "Aura 直连 · 切回系统"
                            !mediaState.hasListenerPermission -> "空间试听 · 授权同步"
                            mediaState.hasActiveSession && !isIdleNowPlaying -> "${mediaState.sourceName} · 空间音频"
                            spotifyAccount.isConnected -> "${spotifyAccount.profile?.displayName ?: "Spotify"} · 轻点即唱"
                            else -> "Aura 空间音频"
                        },
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.weight(1f))

                // Dynamic Canvas Cover + Cinema Dimming + Vision Pro Mini Cover Mode pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(
                                if (motionCoverEnabled) accentColor.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.09f)
                            )
                            .border(
                                1.dp,
                                if (motionCoverEnabled) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f),
                                RoundedCornerShape(100.dp)
                            )
                            .clickable(onClick = onToggleMotionCover)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AuraIcon(
                            AuraIconKind.Motion,
                            tint = if (motionCoverEnabled) Color.White else Color.White.copy(alpha = 0.72f),
                            size = 13.dp
                        )
                        Text(
                            text = when {
                                !motionCoverEnabled -> "动态"
                                isLoadingCanvas -> "匹配中"
                                canvasStream != null -> "MV动态"
                                else -> "光影"
                            },
                            color = if (motionCoverEnabled) Color.White else Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(
                                if (isCinemaDimmed) accentColor.copy(alpha = 0.30f)
                                else Color.White.copy(alpha = 0.09f)
                            )
                            .border(
                                1.dp,
                                if (isCinemaDimmed) accentColor.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.16f),
                                RoundedCornerShape(100.dp)
                            )
                            .clickable(onClick = onToggleCinemaDim)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AuraIcon(
                            AuraIconKind.MoonDim,
                            tint = if (isCinemaDimmed) Color.White else Color.White.copy(alpha = 0.78f),
                            size = 13.dp
                        )
                        Text(
                            text = if (isCinemaDimmed) "已压暗" else "暗场",
                            color = if (isCinemaDimmed) Color.White else Color.White.copy(alpha = 0.86f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(100.dp))
                            .clickable(onClick = onEnterMiniMode)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AuraIcon(AuraIconKind.MiniWindow, tint = Color.White.copy(alpha = 0.88f), size = 13.dp)
                        Text("小窗", color = Color.White.copy(alpha = 0.90f), fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            // Pure 3D floating artwork (Static HD or Looping Motion Canvas!)
            SpatialAlbumStage(
                trackKey = activeTrackKey,
                artwork = displayArtwork,
                palette = mediaState.palette,
                isPlaying = activeIsPlaying,
                isInteractive = isInteractive,
                motionEnabled = motionCoverEnabled,
                motionStream = canvasStream,
                size = 276.dp,
                onTogglePlay = onTogglePlay
            )

            // Track Info + Heart + VisionOS Tactile Seek + Transport
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val idleLead = quickStartTracks.firstOrNull()
                        Text(
                            text = if (isIdleNowPlaying && idleLead != null) idleLead.title else activeTitle.ifBlank { "未在播放" },
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        val sub = if (isIdleNowPlaying && idleLead != null) {
                            "${idleLead.artist}  ·  按播放键立即继续聆听"
                        } else {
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
                        Text(
                            text = sub.ifBlank { "在「搜索发现」直接播放歌曲" },
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 14.sp,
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
                            containerColor = if (isTrackLiked) Color(0xFFFF375F).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f),
                            borderColor = if (isTrackLiked) Color(0xFFFF375F).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.18f),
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

                val liveFrac = if (activeDurationMs > 0L) {
                    (livePositionMs.toFloat() / activeDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val displayFrac = if (isDraggingSeek) dragSeekFraction else liveFrac
                val displayMs = if (isDraggingSeek) (dragSeekFraction * activeDurationMs).toLong() else livePositionMs

                // Floating live scrub-time bubble while pinching/dragging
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
                                    .padding(horizontal = 12.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = formatDurationMs(displayMs),
                                    color = Color(0xFF0A0D16),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Generous spatial-pinch hit target + hover-expanding thumb
                        Slider(
                            value = displayFrac,
                            onValueChange = onSeekDrag,
                            onValueChangeFinished = onSeekFinish,
                            sliderSpec = SliderDefaults.sliderSpec(
                                thumbAreaSize = 36.dp,
                                thumbSize = 14.dp,
                                thumbPressedSize = 22.dp,
                                thumbHoverSize = 19.dp,
                                trackHeight = 7.dp
                            ),
                            colors = SliderDefaults.sliderColors(
                                progressColor = Color.White.copy(alpha = 0.96f),
                                trackColor = Color.White.copy(alpha = 0.22f),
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
                    Text(text = formatDurationMs(displayMs), color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
                    Text(text = formatDurationMs(activeDurationMs), color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.offset(z = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassCircleButton(size = 48.dp, enabled = !isIdleNowPlaying, onClick = onPrev) {
                        AuraIcon(AuraIconKind.Previous, tint = Color.White, size = 21.dp)
                    }
                    GlassCircleButton(
                        size = 62.dp,
                        containerColor = Color.White.copy(alpha = 0.95f),
                        borderColor = Color.White,
                        elevationZ = 16.dp,
                        onClick = onTogglePlay
                    ) {
                        AuraIcon(
                            if (activeIsPlaying) AuraIconKind.Pause else AuraIconKind.Play,
                            tint = Color(0xFF0A0D16),
                            size = 26.dp
                        )
                    }
                    GlassCircleButton(size = 48.dp, enabled = !isIdleNowPlaying, onClick = onNext) {
                        AuraIcon(AuraIconKind.Next, tint = Color.White, size = 21.dp)
                    }
                }
            }
        }

        // RIGHT COLUMN: Luminous Glass Bilingual Lyrics & Live HD Queue Panel
        Column(
            modifier = Modifier
                .weight(0.55f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(30.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
                    ),
                    RoundedCornerShape(30.dp)
                )
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(100.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentedGlassChip(
                        label = if (isIdleNowPlaying && quickStartTracks.isNotEmpty()) "继续聆听" else "动态歌词",
                        icon = if (isIdleNowPlaying && quickStartTracks.isNotEmpty()) AuraIconKind.Sparkles else AuraIconKind.Lyrics,
                        selected = rightPanel == 0,
                        onClick = { onSelectRightPanel(0) }
                    )
                    SegmentedGlassChip(
                        label = if (queueCount > 0) "播放队列 ($queueCount)" else "播放队列",
                        icon = AuraIconKind.Queue,
                        selected = rightPanel == 1,
                        onClick = { onSelectRightPanel(1) }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (rightPanel == 0 && !(isIdleNowPlaying && quickStartTracks.isNotEmpty())) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(100.dp))
                                .auraHover()
                                .background(
                                    if (bilingualEnabled) accentColor.copy(alpha = 0.28f)
                                    else Color.White.copy(alpha = 0.09f)
                                )
                                .border(
                                    1.dp,
                                    if (bilingualEnabled) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.18f),
                                    RoundedCornerShape(100.dp)
                                )
                                .clickable(onClick = onToggleBilingual)
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "译",
                                color = if (bilingualEnabled) Color.White else Color.White.copy(alpha = 0.66f),
                                fontSize = 13.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(
                                if (isFloatingLyricsOpen) accentColor.copy(alpha = 0.30f)
                                else Color.White.copy(alpha = 0.09f)
                            )
                            .border(
                                1.dp,
                                if (isFloatingLyricsOpen) accentColor.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.18f),
                                RoundedCornerShape(100.dp)
                            )
                            .clickable(onClick = onToggleFloatingLyrics)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        AuraIcon(
                            AuraIconKind.DetachLyrics,
                            tint = if (isFloatingLyricsOpen) Color.White else accentColor,
                            size = 14.dp
                        )
                        Text(
                            text = if (isFloatingLyricsOpen) "已拆出" else "浮词",
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .auraHover()
                            .background(Color.White.copy(alpha = 0.11f))
                            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(100.dp))
                            .clickable(onClick = onWatchMv)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AuraIcon(AuraIconKind.Video, tint = accentColor, size = 15.dp)
                        Text("看 MV", color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val panel = rightPanel
                if (panel == 0) {
                    if (isIdleNowPlaying && quickStartTracks.isNotEmpty()) {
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
                            positionMs = livePositionMs,
                            isPlaying = activeIsPlaying,
                            trackTitle = activeTitle,
                            trackArtist = activeArtist,
                            accentColor = accentColor,
                            onSeekToMs = onSeekToMs,
                            onWatchMv = onWatchMv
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

            // Compact inline spatial control strip (replaces bottom Dock so it NEVER collides with play button!)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color.Black.copy(alpha = 0.22f))
                    .border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(100.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isDirect) {
                    GlassCircleButton(
                        size = 34.dp,
                        enabled = !isIdleNowPlaying && mediaState.shuffleAction != null,
                        containerColor = if (mediaState.isShuffleActive) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        borderColor = if (mediaState.isShuffleActive) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                        onClick = onToggleShuffle
                    ) {
                        AuraIcon(
                            AuraIconKind.Shuffle,
                            tint = if (mediaState.isShuffleActive) accentColor else Color.White.copy(alpha = 0.85f),
                            size = 15.dp
                        )
                    }
                    val repeatActive = mediaState.repeatMode > 0
                    GlassCircleButton(
                        size = 34.dp,
                        enabled = !isIdleNowPlaying && mediaState.repeatAction != null,
                        containerColor = if (repeatActive) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        borderColor = if (repeatActive) accentColor.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                        onClick = onToggleRepeat
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AuraIcon(
                                AuraIconKind.Repeat,
                                tint = if (repeatActive) accentColor else Color.White.copy(alpha = 0.85f),
                                size = 15.dp
                            )
                            if (mediaState.repeatMode == 2) {
                                Text(
                                    text = "1",
                                    color = accentColor,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    GlassCircleButton(
                        size = 34.dp,
                        enabled = !isIdleNowPlaying && mediaState.radioAction != null,
                        onClick = onStartRadio
                    ) {
                        AuraIcon(AuraIconKind.Radio, tint = Color.White.copy(alpha = 0.85f), size = 15.dp)
                    }
                    Box(Modifier.width(1.dp).height(18.dp).background(Color.White.copy(alpha = 0.14f)))
                }

                AuraIcon(AuraIconKind.Volume, tint = Color.White.copy(alpha = 0.74f), size = 16.dp)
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
                        trackColor = Color.White.copy(alpha = 0.22f),
                        thumbColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.11f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(100.dp))
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AuraIcon(AuraIconKind.Search, tint = Color.White, size = 13.dp)
                    Text("点歌", color = Color.White, fontSize = 12.sp)
                }
            }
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
                    .clip(RoundedCornerShape(20.dp))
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
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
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
                    Text("继续播放 · 我喜欢的音乐", color = Color.White, fontSize = 16.sp)
                    Text(
                        text = "${spotifyAccount.likedTotal.coerceAtLeast(spotifyAccount.likedSongs.size)} 首红心收藏 · 后台无损秒开",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.sp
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
                text = if (spotifyAccount.isConnected) "最近听过 · 点封面开唱" else "精选推荐 · 轻点即听",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 15.sp
            )
            Text(
                text = "搜索更多",
                color = accentColor,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .clickable(onClick = onOpenSearch)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        val quickGrid = tracks.take(8)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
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
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                        .clickable { onPlayTrack(track, tracks) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ArtworkThumb(bitmap = bmp, size = 48.dp, corner = 10.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(track.artist, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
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
    trackTitle: String,
    trackArtist: String,
    accentColor: Color,
    onSeekToMs: (Long) -> Unit,
    onWatchMv: () -> Unit,
) {
    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 24.dp)
                Spacer(Modifier.height(12.dp))
                Text("正在匹配时间轴歌词...", color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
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
                    text = if (payload?.isInstrumental == true) "纯音乐 · 沉浸聆听" else "纯粹声场 · 暂无同步歌词",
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
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color.White.copy(alpha = 0.13f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(100.dp))
                        .clickable(onClick = onWatchMv)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuraIcon(AuraIconKind.Video, tint = accentColor, size = 16.dp)
                    Text("在空间影院观看相关 MV / Live", color = Color.White, fontSize = 13.sp)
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
                contentPadding = PaddingValues(top = 28.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Apple Music style prelude indicator while waiting for line 1 during intro
                if (payload?.isSynced == true && activeIndex == -1) {
                    item(key = "prelude_dots") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiveAudioWaveBars(
                                isPlaying = isPlaying,
                                color = accentColor,
                                barCount = 3,
                                height = 14.dp,
                                barWidth = 3.5.dp
                            )
                            Text(
                                text = if (isPlaying) "前奏聆听中 · 即将进入首句" else "前奏 · 按播放键继续",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                itemsIndexed(lines, key = { idx, l -> "lrc_${idx}_${l.timeMs}" }) { index, line ->
                    val isCurrent = index == activeIndex
                    val isPreludeNext = payload?.isSynced == true && activeIndex == -1 && index == 0
                    val dist = if (activeIndex >= 0) kotlin.math.abs(index - activeIndex) else index + 1
                    val isPast = activeIndex >= 0 && index < activeIndex
                    val targetAlpha = when {
                        payload?.isSynced != true -> 0.88f
                        isUserBrowsingLyrics -> if (isCurrent) 1.0f else 0.78f
                        isCurrent -> 1.0f
                        isPreludeNext -> 0.84f
                        isPast -> if (dist == 1) 0.42f else 0.24f
                        dist == 1 -> 0.64f
                        dist == 2 -> 0.42f
                        else -> 0.24f
                    }
                    val animAlpha by animateFloatAsState(targetAlpha, tween(340), label = "lrcAlpha")
                    val animScale by animateFloatAsState(
                        targetValue = if (isCurrent) 1.04f else 0.98f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 230f),
                        label = "lrcScale"
                    )
                    // True stereoscopic Z-axis depth stratification: active singing line physically floats toward your eyes!
                    val animZ by animateDpAsState(
                        targetValue = when {
                            isCurrent -> 24.dp
                            dist == 1 && !isUserBrowsingLyrics -> 8.dp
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
                            .background(
                                if (isCurrent) {
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.13f),
                                            accentColor.copy(alpha = 0.09f),
                                            Color.Transparent
                                        )
                                    )
                                } else {
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            )
                            .clickable(enabled = payload?.isSynced == true) {
                                isUserBrowsingLyrics = false
                                onSeekToMs(line.timeMs)
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .graphicsLayer {
                                alpha = animAlpha
                                scaleX = animScale
                                scaleY = animScale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                    ) {
                        Text(
                            text = line.text,
                            color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.94f),
                            fontSize = if (isCurrent) 24.sp else 19.sp,
                            fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                            lineHeight = if (isCurrent) 32.sp else 26.sp
                        )
                        if (bilingualEnabled && !line.translation.isNullOrBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = line.translation,
                                color = if (isCurrent) accentColor.copy(alpha = 0.96f) else Color.White.copy(alpha = 0.78f),
                                fontSize = if (isCurrent) 15.sp else 13.5.sp,
                                lineHeight = 20.sp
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
                .padding(end = 6.dp, bottom = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .auraHover()
                    .background(Color(0xE0101626))
                    .border(1.dp, accentColor.copy(alpha = 0.60f), RoundedCornerShape(100.dp))
                    .clickable {
                        isUserBrowsingLyrics = false
                        lyricsScope.launch {
                            val offsetPx = if (viewportHeightPx > 0) -(viewportHeightPx * 0.28f).toInt() else 0
                            listState.animateScrollToItem(activeIndex, scrollOffset = offsetPx)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AuraIcon(AuraIconKind.Lyrics, tint = accentColor, size = 13.dp)
                Text("回到当前句", color = Color.White, fontSize = 12.sp)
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
                    .background(if (isAct) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.05f))
                    .border(
                        1.dp,
                        if (isAct) accentColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelectIndex(idx) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                    if (isAct) LiveAudioWaveBars(isPlaying = isPlaying, color = accentColor, barCount = 3, height = 14.dp)
                    else Text("${idx + 1}", color = Color.White.copy(alpha = 0.48f), fontSize = 12.sp)
                }
                ArtworkThumb(bitmap = bmp, size = 44.dp, corner = 10.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text("当前音源未提供待播队列，可在「搜索发现」直接点歌", color = Color.White.copy(alpha = 0.60f), fontSize = 14.sp)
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
                    .border(
                        1.dp,
                        if (item.isActive) accentColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.08f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelectQueueItem(item) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                    if (item.isActive) LiveAudioWaveBars(isPlaying = isPlaying, color = accentColor, barCount = 3, height = 14.dp)
                    else Text("${idx + 1}", color = Color.White.copy(alpha = 0.48f), fontSize = 12.sp)
                }
                val remoteBmp = if (item.artwork == null && !item.artworkUri.isNullOrBlank()) {
                    rememberRemoteBitmap(item.artworkUri, maxDim = 200)
                } else null
                ArtworkThumb(bitmap = item.artwork ?: remoteBmp, size = 44.dp, corner = 10.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = if (item.isActive) Color.White else Color.White.copy(alpha = 0.92f),
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.subtitle.isNotBlank()) {
                        Text(item.subtitle, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    onWatchTrackMv: (CatalogTrack) -> Unit,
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
                Text("搜索与发现", color = Color.White, fontSize = 24.sp)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isSpotifyConnected) "Spotify 正版直搜 · 后台无损秒切" else "点选即可开唱 · 右侧按钮秒看 MV",
                    color = if (isSpotifyConnected) Color(0xFF4ADE80).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.62f),
                    fontSize = 12.sp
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
                Text("搜索", color = Color(0xFF0A0D16), fontSize = 14.sp)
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
                        .border(
                            1.dp,
                            if (active) accentColor.copy(alpha = 0.68f) else Color.White.copy(alpha = 0.15f),
                            RoundedCornerShape(100.dp)
                        )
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
                    fontSize = 15.sp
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
                        .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(100.dp))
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
                        else -> "Spotify 官方直驱无损"
                    },
                    color = if (discoveryChannel == -1) Color(0xFF4ADE80).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.56f),
                    fontSize = 12.sp
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        if (isSearching || (!showingSearch && isLoadingChannel && list.isEmpty())) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 26.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (isSearching) "正在检索全网曲库..." else "正在加载精选频道...", color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
                }
            }
        } else if (list.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("没找到匹配曲目，换个关键词试试", color = Color.White.copy(alpha = 0.62f), fontSize = 14.sp)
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
                        onWatchMv = { onWatchTrackMv(track) }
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
    onWatchMv: () -> Unit,
) {
    val bmp = rememberTrackArtworkBitmap(track, maxDim = 240)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .auraSpatialCardHover(popScale = 1.028f)
            .background(if (isPlayingNow) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.075f))
            .border(
                1.dp,
                if (isPlayingNow) accentColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.13f),
                RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onPlay)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ArtworkThumb(bitmap = bmp, size = 56.dp, corner = 12.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 12.sp,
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
                    Text("Spotify", color = Color(0xFF4ADE80).copy(alpha = 0.80f), fontSize = 10.sp)
                }
            }
        }
        if (canAddToQueue) {
            GlassCircleButton(size = 34.dp, containerColor = Color.White.copy(alpha = 0.09f), onClick = onAddToQueue) {
                AuraIcon(AuraIconKind.Plus, tint = Color.White.copy(alpha = 0.88f), size = 15.dp)
            }
        }
        GlassCircleButton(size = 34.dp, containerColor = Color.White.copy(alpha = 0.10f), onClick = onWatchMv) {
            AuraIcon(AuraIconKind.Video, tint = accentColor, size = 15.dp)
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
    onWatchTrackMv: (CatalogTrack) -> Unit,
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
                headerSub = "${pl.subtitle}  ·  $totalExpected 首 Spotify 官方正版曲目"
                coverUrl = detail?.coverUrl
                isLikedHeader = false
                tracks = detail?.tracks.orEmpty()
                isLoadingTracks = detail == null
                contextUri = "spotify:playlist:${pl.playlistId}"
            }
        }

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
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(100.dp))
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFFEC4899)))
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AuraIcon(AuraIconKind.HeartFilled, tint = Color.White, size = 24.dp)
                    }
                } else {
                    ArtworkThumb(bitmap = coverBmp, size = 54.dp, corner = 12.dp)
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(headerTitle, color = Color.White, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(headerSub, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(Color(0xFF1DB954))
                        .clickable {
                            if (contextUri != null) {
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
                        text = if (spotifyAccount.isConnected) "无损静默开播" else "在 Spotify 播放整单",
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
                    Text("这个歌单里暂时没有可播放曲目", color = Color.White.copy(alpha = 0.62f), fontSize = 14.sp)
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
                                .border(
                                    1.dp,
                                    if (isNowPlaying) accentColor.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.11f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onPlayCollectionTrack(t, tracks, contextUri) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArtworkThumb(bitmap = thumb, size = 42.dp, corner = 9.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.artist, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatDurationMs(t.durationMs), color = Color.White.copy(alpha = 0.45f), fontSize = 11.sp)
                            if (spotifyAccount.isConnected && !t.spotifyUri.isNullOrBlank()) {
                                GlassCircleButton(size = 30.dp, onClick = { onAddToQueue(t) }) {
                                    AuraIcon(AuraIconKind.Plus, tint = Color.White.copy(alpha = 0.85f), size = 13.dp)
                                }
                            }
                            GlassCircleButton(size = 30.dp, onClick = { onWatchTrackMv(t) }) {
                                AuraIcon(AuraIconKind.Video, tint = accentColor, size = 13.dp)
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
                                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(100.dp))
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
            .padding(horizontal = 32.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(bottom = 88.dp)
    ) {
        // 1. Personal Spotify Account Connection Banner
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
                            .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(24.dp))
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
                                fontSize = 12.sp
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
                            Text("点击直接后台静默续听", color = Color.White.copy(alpha = 0.54f), fontSize = 12.sp)
                        }

                        if (spotifyAccount.recentlyPlayed.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.White.copy(alpha = 0.05f))
                                    .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp)),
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
                                            .clip(RoundedCornerShape(20.dp))
                                            .auraHover()
                                            .background(Color.White.copy(alpha = 0.075f))
                                            .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(20.dp))
                                            .clickable {
                                                onPlayCollectionTrack(track, spotifyAccount.recentlyPlayed, null)
                                            }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                                    ) {
                                        ArtworkThumb(bitmap = art, size = 76.dp, corner = 14.dp)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(track.title, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 18.sp)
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
                            Text("私人与收藏歌单实时同步 · 横滑浏览", color = Color(0xFF4ADE80).copy(alpha = 0.85f), fontSize = 12.sp)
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
                                        .clip(RoundedCornerShape(22.dp))
                                        .auraHover()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF1F2937), Color(0xFF111827))
                                            )
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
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
                                        Text(pl.name, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                        containerColor = Color(0xFF1DB954).copy(alpha = 0.92f),
                                        borderColor = Color.White.copy(alpha = 0.38f),
                                        onClick = { onPlayPlaylistUri(pl.uri, pl.name) },
                                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                                    ) {
                                        AuraIcon(AuraIconKind.Play, tint = Color(0xFF07140D), size = 14.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Official Spotify Curated Playlists
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Spotify 官方精选歌单", color = Color.White, fontSize = 21.sp)
                    Text("点卡片看完整歌单 · 点播放键直接开播", color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp)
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
                                        .clip(RoundedCornerShape(22.dp))
                                        .auraSpatialCardHover(popScale = 1.042f)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    Color(pl.accentHex).copy(alpha = 0.68f),
                                                    Color(pl.secondaryHex).copy(alpha = 0.54f)
                                                )
                                            )
                                        )
                                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(22.dp))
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
                                        Text(pl.title, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

        // 5. Current Live Spotify Queue
        item {
            Text("当前 Spotify 播放队列 (${state.queue.size})", color = Color.White, fontSize = 20.sp)
        }

        if (state.queue.isEmpty()) {
            item {
                Text("点选上方任意歌单或单曲即可生成播放队列", color = Color.White.copy(alpha = 0.58f), fontSize = 14.sp)
            }
        } else {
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
                                .border(
                                    1.dp,
                                    if (q.isActive) accentColor.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.11f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onSkipQueueItem(q) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ArtworkThumb(bitmap = q.artwork ?: remoteBmp, size = 46.dp, corner = 11.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(q.title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(q.subtitle, color = Color.White.copy(alpha = 0.60f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                .border(
                    1.dp,
                    Brush.horizontalGradient(
                        listOf(Color(0xFF1DB954).copy(alpha = 0.60f), Color.White.copy(alpha = 0.16f))
                    ),
                    RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1DB954).copy(alpha = 0.24f))
                    .border(1.dp, Color(0xFF1DB954).copy(alpha = 0.60f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AuraIcon(AuraIconKind.User, tint = Color(0xFF4ADE80), size = 24.dp)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("连接你的 Spotify 个人账号", color = Color.White, fontSize = 18.sp)
                Text(
                    text = "同步个人歌单、红心喜欢与最近播放（游客模式免登即可畅享下方官方歌单、动态封面与巨幕 MV）",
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
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(100.dp))
                        .clickable(onClick = onOpenByok)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuraIcon(AuraIconKind.KeySettings, tint = Color.White.copy(alpha = 0.88f), size = 14.dp)
                    Text(
                        text = if (account.customClientId.isNotBlank()) "BYOK 已配" else "BYOK",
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
                        fontSize = 14.sp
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
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(Color(0xFF1DB954).copy(alpha = 0.45f), Color.White.copy(alpha = 0.14f))
                ),
                RoundedCornerShape(24.dp)
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xFF1DB954).copy(alpha = 0.24f))
                .border(1.2.dp, Color(0xFF4ADE80).copy(alpha = 0.70f), CircleShape),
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(Color(0xFF1DB954).copy(alpha = 0.22f))
                        .border(1.dp, Color(0xFF4ADE80).copy(alpha = 0.55f), RoundedCornerShape(100.dp))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (account.profile?.isPremium == true) "Premium 后台无损直驱" else "Spotify 个人曲库 · 实时同步",
                        color = Color(0xFF4ADE80),
                        fontSize = 11.sp
                    )
                }
            }
            Text(
                text = if (account.isLoadingLibrary) "正在同步个人歌单、红心与最近播放..."
                else "${account.userPlaylists.size} 个个人歌单  ·  ${account.likedTotal} 首红心喜欢  ·  ${account.recentlyPlayed.size} 首最近播放",
                color = Color.White.copy(alpha = 0.66f),
                fontSize = 12.sp
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(100.dp))
                .clickable(enabled = !account.isLoadingLibrary, onClick = onRefresh)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuraIcon(AuraIconKind.Refresh, tint = accentColor, size = 14.dp)
            Text("同步曲库", color = Color.White, fontSize = 12.sp)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(100.dp))
                .clickable(onClick = onOpenByok)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("BYOK", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .auraHover()
                .background(Color.White.copy(alpha = 0.07f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(100.dp))
                .clickable(onClick = onDisconnect)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text("断开", color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp)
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
                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(100.dp))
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
                        placeholder = { Text("搜任意歌曲 MV / 演唱会 Live，如：周杰伦 晴天 / Yoasobi Live") },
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
                            .border(
                                1.dp,
                                if (hasNewTrackToSync) accentColor.copy(alpha = 0.85f) else accentColor.copy(alpha = 0.56f),
                                RoundedCornerShape(100.dp)
                            )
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

                // Bilibili Account Pill (QR login unlocks 1080P+ / 1080P60 / 4K, max width guarded!)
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
                        .border(
                            1.dp,
                            if (biliAccount.isConnected) Color(0xFFFB7299).copy(alpha = 0.72f)
                            else Color(0xFFFB7299).copy(alpha = 0.48f),
                            RoundedCornerShape(100.dp)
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
                            if (biliAccount.isVip) "${biliAccount.uname} · 4K" else "${biliAccount.uname} · 1080P"
                        } else "B站解锁 1080P+/4K",
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .auraHover()
                        .background(
                            if (isCinemaDimmed) accentColor.copy(alpha = 0.32f)
                            else Color.White.copy(alpha = 0.11f)
                        )
                        .border(
                            1.dp,
                            if (isCinemaDimmed) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                            RoundedCornerShape(100.dp)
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
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(100.dp))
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
                        .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(24.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "MV 与现场源 (${mvItems.size})",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))

                    if (isLoadingList) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            LiveAudioWaveBars(isPlaying = true, color = accentColor, barCount = 5, height = 22.dp)
                        }
                    } else if (mvItems.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("上方搜歌名即可找高清 MV", color = Color.White.copy(alpha = 0.56f), fontSize = 13.sp)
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
                                        .clip(RoundedCornerShape(14.dp))
                                        .auraHover()
                                        .background(if (isSel) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.055f))
                                        .border(
                                            1.dp,
                                            if (isSel) accentColor.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.09f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSelectMv(item) }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(98.dp)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(10.dp))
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
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                            ) {
                                                Text(item.durationText, color = Color.White, fontSize = 10.sp)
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
                                            text = listOf(item.author, item.viewCountText)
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
private fun SegmentedGlassChip(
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
        Text(text = label, color = if (selected) Color.White else Color.White.copy(alpha = 0.64f), fontSize = 13.sp)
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
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(corner)),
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
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(28.dp))
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuraIcon(AuraIconKind.MusicNote, tint = Color.White, size = 44.dp)
            Spacer(Modifier.height(16.dp))
            Text("开启媒体会话同步", color = Color.White, fontSize = 22.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "授权通知访问后，Aura Music 将直连后台 Spotify，支持空间动效封面、双语同步歌词、播控和队列切歌。",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 14.sp,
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
                Text("立即授权", color = Color(0xFF0A0D16), fontSize = 14.sp)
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
            .clip(RoundedCornerShape(38.dp))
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
                .border(
                    width = 1.4.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.24f)
                        )
                    ),
                    shape = RoundedCornerShape(38.dp)
                )
        )

        // Subtle paused pill badge when paused and overlay is hidden so playback state is always clear at a glance
        if (!showOverlay && !isPlaying) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(100.dp))
                    .padding(horizontal = 11.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                AuraIcon(AuraIconKind.Pause, tint = Color.White.copy(alpha = 0.88f), size = 10.dp)
                Text(if (isIdle) "轻点开唱" else "已暂停", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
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
                        Text(title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(artist, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xF2101524))
                .border(1.2.dp, Color(0xFFFB7299).copy(alpha = 0.45f), RoundedCornerShape(30.dp))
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
                        .background(Color(0xFFFB7299).copy(alpha = 0.22f))
                        .border(2.dp, Color(0xFFFB7299).copy(alpha = 0.75f), CircleShape),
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
                        .border(1.dp, Color(0xFFFB7299).copy(alpha = 0.70f), RoundedCornerShape(100.dp))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = account.vipLabel.ifBlank { if (account.isVip) "大会员 · 已解锁 1080P60 / 4K 超清" else "已登录 · 已解锁 1080P 高清" },
                        color = Color(0xFFFFB4C8),
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "MV 影院已自动启用 DASH 超清合流，播 MV 时点击右上角画质标签可自由切换清晰度。",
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
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(100.dp))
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
                    text = "登录普通账号立即解锁 1080P 高清，大会员解锁 1080P+ / 60帧 / 4K 超清 MV",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )

                Box(
                    modifier = Modifier
                        .size(216.dp)
                        .clip(RoundedCornerShape(22.dp))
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
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xF20D1220))
                .border(1.2.dp, Color(0xFF1DB954).copy(alpha = 0.50f), RoundedCornerShape(30.dp))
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
                    Text("Spotify 自定义 Client ID (BYOK)", color = Color.White, fontSize = 19.sp)
                }
                GlassCircleButton(size = 34.dp, onClick = onDismiss) {
                    AuraIcon(AuraIconKind.Close, tint = Color.White, size = 15.dp)
                }
            }

            Text(
                text = "Aura Music 免登录即可直接畅听空间曲库、双语歌词、悬浮歌词窗与超清 MV。如需连接个人 Spotify 曲库，可在此填写你自己的 Spotify Developer App Client ID（无需 Client Secret，采用安全 PKCE 授权）。",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Redirect URI：${SpotifyApiClient.REDIRECT_URI}",
                    color = accentColor.copy(alpha = 0.95f),
                    fontSize = 12.5.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .border(1.dp, Color(0xFF1DB954).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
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
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = inputId,
                    onValueChange = { inputId = it.trim() },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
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
                    Text("保存配置", color = Color(0xFF06160D), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
