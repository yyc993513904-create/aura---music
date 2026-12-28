package com.taka.auravinyl.content

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.taka.auravinyl.data.RemoteImageCache
import com.taka.auravinyl.media.DirectPlayerState
import com.taka.auravinyl.media.MediaBridge
import com.taka.auravinyl.media.NowPlayingState
import com.taka.auravinyl.media.SpatialAudioEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val SPOTIFY = "com.spotify.music"
internal const val NETEASE = CloudCapture.NETEASE
internal const val QISHUI = CloudCapture.QISHUI
internal fun supportedPlayer(pkg:String) = pkg==SPOTIFY || CloudCapture.supports(pkg)

// Identity stays inside the player. Only a boundary event, a bitmap and
// the original live music features are passed to the visualizers.
private data class Song(val source: String, val id: String, val title: String,
                        val artist: String, val album: String, val durationMs: Long)
private data class PlayerSource(val owned: Int?, val blocked: Boolean, val playing: Boolean,
                                val song: Song?, val art: Bitmap?, val url: String?, val player: String=SPOTIFY,
                                val connected: Boolean=true)
private fun Song.hasTitle() = title.isNotBlank() && title != "等待播放曲目"
private fun Song.hasArtist() = artist.isNotBlank() && when (source) {
    SPOTIFY -> !artist.equals("Spotify", ignoreCase=true)
    NETEASE, QISHUI -> artist != CloudCapture.label(source)
    else -> true
}

// Only conflicting evidence denotes a boundary. Absence of a previously
// known field is common in a session callback, even between two full updates.
private fun Song.changedFrom(last: Song): Boolean {
    if (source != last.source) return true
    val identified = id.isNotBlank() && last.id.isNotBlank()
    if (identified && id != last.id) return true
    if (!hasTitle() || !last.hasTitle()) return false
    if (title != last.title) return true
    if (identified) return false
    if (hasArtist() && last.hasArtist() && artist != last.artist) return true
    if (album.isNotBlank() && last.album.isNotBlank() && album != last.album) return true
    // Some notifications alternate between a rounded second and milliseconds.
    return durationMs > 0 && last.durationMs > 0 && kotlin.math.abs(durationMs-last.durationMs) > 2000L
}

// Only the identity tracker carries forward metadata. Artwork always uses
// the exact current callback, so a late cover cannot cross recordings.
private fun Song.enrichedBy(newer: Song): Song = copy(
    id = id.ifBlank { newer.id },
    title = if (hasTitle()) title else newer.title,
    artist = if (hasArtist()) artist else newer.artist,
    album = album.ifBlank { newer.album },
    durationMs = if (durationMs > 0) durationMs else newer.durationMs
)

private data class ExactCover(val song: Song, val url: String, val bitmap: Bitmap)

private fun NowPlayingState.sessionSong(): Song? {
    if (!hasListenerPermission || !hasActiveSession || !supportedPlayer(packageName) ||
        (mediaId.isBlank() && (title.isBlank() || title == "等待播放曲目"))) return null
    return Song(packageName, mediaId.trim(), title.trim(), artist.trim(), album.trim(), durationMs)
}

private fun sourceOf(direct: DirectPlayerState, session: Int, media: NowPlayingState): PlayerSource {
    if (direct.isActive) {
        val song = direct.currentTrack?.let { Song("local", it.id, it.title, it.artist, it.album, direct.durationMs) }
        return PlayerSource(session.coerceAtLeast(0), false, direct.isPlaying, song,
            direct.artwork.takeIf { song != null }, null)
    }
    val blocked = media.hasActiveSession && media.packageName.isNotBlank() && !supportedPlayer(media.packageName)
    val song = media.sessionSong()
    return PlayerSource(null, blocked, media.isPlaying && !blocked, song,
        media.artwork.takeIf { song != null }, media.highResArtworkUrl.takeIf { song != null },
        media.packageName.takeIf(::supportedPlayer) ?: SPOTIFY,
        media.hasListenerPermission && media.hasActiveSession && supportedPlayer(media.packageName))
}

/**
 * The remote activity can pause the window frame clock. Observe the player
 * flows on the main looper for the lifetime of the session, independently
 * of whether the player surface is currently drawing.
 */
@Composable
internal fun bindPlayerCover(tide: TideSession, direct: SpatialAudioEngine,
                             bridge: MediaBridge): (NowPlayingState) -> Bitmap? {
    val owner = rememberCoroutineScope()
    var exact by remember(tide, direct, bridge) { mutableStateOf<ExactCover?>(null) }
    DisposableEffect(tide, direct, bridge) {
        val transport: (Int) -> Boolean = action@{ command ->
            if(tide.closed || tide.unsupported) return@action false
            val local = direct.state.value
            val remote = bridge.state.value
            when {
                local.isActive && tide.ownedId!=null -> {
                    if(local.isLoading) return@action false
                    when(command){
                        1 -> if(local.queue.isNotEmpty()) direct.playQueueIndex((local.queueIndex+local.queue.size-1)%local.queue.size) else return@action false
                        2 -> direct.togglePlayPause()
                        3 -> if(local.queue.isNotEmpty()) direct.skipNext() else return@action false
                        else -> return@action false
                    }
                }
                !local.isActive && tide.ownedId==null && remote.hasListenerPermission && remote.hasActiveSession -> {
                    return@action bridge.dispatchImmersive(tide.externalPackage, command)
                }
                else -> return@action false
            }
            true
        }
        tide.transport=transport
        val binding = owner.launch(Dispatchers.Main.immediate) {
            var previous: Song? = null
            var fetching: Job? = null
            combine(direct.state, direct.ownedSession, bridge.state) { local, id, remote ->
                sourceOf(local, id, remote)
            }
                .distinctUntilChanged()
                .collect { source ->
                    if (tide.closed) return@collect
                    fetching?.cancel()
                    if (tide.externalPackage!=source.player || tide.unsupported!=source.blocked ||
                        tide.ownedId!=source.owned) previous=null
                    tide.selectPlayer(source.owned, source.blocked, source.player)
                    tide.canResume = source.connected && !source.blocked && source.owned!=0
                    tide.transportPlaying = source.playing
                    val song = source.song
                    // A transient metadata gap hides the picture, but must not
                    // erase the current musical phrase from the recognizer.
                    if (song != null) {
                        val last = previous
                        val changed = previous?.let { song.changedFrom(it) } == true
                        if (changed) tide.nextTrack()
                        val current = if (changed || last == null) song else last.enrichedBy(song)
                        tide.keepsakes.identify(current.source, current.id, current.title,
                            current.artist.takeIf { current.hasArtist() }.orEmpty(), current.album,
                            current.durationMs, keepLive = last != null && !changed)
                        previous = current
                    } else if (previous == null || !source.connected) {
                        tide.keepsakes.identify("","","","")
                        previous = null
                    }
                    val url = source.url
                    exact = exact?.takeIf { it.song == song && it.url == url }
                    if (song == null || url.isNullOrBlank() || exact != null) return@collect
                    // Only an explicit URI from this session is eligible.
                    // Never search by title or borrow a home-screen thumbnail.
                    fetching = launch fetch@{
                        val bitmap = RemoteImageCache.load(url, maxDim = 900) ?: return@fetch
                        if (!isActive || tide.closed || bitmap.isRecycled ||
                            sourceOf(direct.state.value, direct.ownedSession.value, bridge.state.value) != source)
                            return@fetch
                        exact = ExactCover(song, url, bitmap)
                    }
                }
        }
        onDispose {
            if(tide.transport===transport){ tide.transport=null; tide.canResume=false }
            binding.cancel()
        }
    }
    // A minimized player can skip recomposition across several songs. Read
    // the latest completed result at the point of use, including on exit.
    return remember(tide, direct, bridge) {
        { media: NowPlayingState ->
            exact?.takeIf { it.song == media.sessionSong() && it.url == media.highResArtworkUrl }
                ?.bitmap?.takeUnless { it.isRecycled }
        }
    }
}
