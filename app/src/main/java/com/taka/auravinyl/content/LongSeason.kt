package com.taka.auravinyl.content

import com.taka.auravinyl.media.NowPlayingState
import java.text.Normalizer
import java.util.Locale

/** A catalogue choice only. No song data or timing enters the renderer. */
internal object LongSeason {
    const val spotifyId = "08b1bCjsKjMzhjBm0qhkof"
    const val neteaseId = "22733752"
    const val title = "LONG SEASON"
    const val artist = "Fishmans"
    fun eligible(pkg: String) = pkg == SPOTIFY || pkg == NETEASE
    fun source(last: String, active: String, installed: (String) -> Boolean) =
        listOf(last, active, SPOTIFY, NETEASE).distinct().firstOrNull { eligible(it) && installed(it) }
    fun label(pkg: String) = if (pkg == NETEASE) "网易云" else "Spotify"
    fun link(pkg: String) = when (pkg) {
        NETEASE -> "https://music.163.com/song?id=$neteaseId"
        SPOTIFY -> "spotify:track:$spotifyId"
        else -> error("Unsupported source")
    }
    private val spacing = Regex("[\\s\\p{Z}]+")
    private fun normalized(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC)
        .trim().replace(spacing, " ").lowercase(Locale.ROOT)
    private val spotifyKey = Regex("[a-zA-Z0-9]{22}")
    private val spotifyUrl = Regex("""https://open[.]spotify[.]com/(?:intl-[a-zA-Z-]+/)?track/([a-zA-Z0-9]{22})(?:$|[?#/])""")
    private val neteaseKey = Regex("[0-9]+")
    private val neteaseUri = Regex("""(?:[?&]id=|/song/|^song:)(\d+)(?:$|[?&#/])""")

    // Opaque session IDs are legal. Only compare identifiers in a known namespace.
    fun matches(pkg: String, track: NowPlayingState): Boolean {
        if (!eligible(pkg) || track.packageName != pkg || !track.hasListenerPermission ||
            !track.hasActiveSession || track.durationMs !in 2_112_000L..2_119_000L) return false
        if (track.recordingYear != null && track.recordingYear != 1996) return false
        if (normalized(track.title) != "long season" ||
            normalized(track.artist) !in listOf("fishmans", "フィッシュマンズ")) return false
        val album = normalized(track.album)
        if (album.isNotEmpty() && album != "long season") return false
        val id = track.mediaId.trim()
        val known = if (pkg == SPOTIFY) {
            when {
                id.startsWith("spotify:track:") -> id.removePrefix("spotify:track:")
                id.startsWith("https://open.spotify.com/") -> spotifyUrl.find(id)?.groupValues?.get(1) ?: return false
                id.startsWith("spotify:") -> return false
                spotifyKey.matches(id) -> id
                else -> null
            }
        } else {
            when {
                neteaseKey.matches(id) -> id
                id.startsWith("orpheus://") || id.startsWith("https://music.163.com/") ||
                    id.startsWith("song:") -> neteaseUri.find(id)?.groupValues?.get(1) ?: return false
                else -> null
            }
        }
        return if (known == null) album == "long season"
        else known == if (pkg == SPOTIFY) spotifyId else neteaseId
    }

    /** Reject stale audio, discontinuities and the first frames left by another song. */
    class Confirmation {
        private var since = -1L
        private var lastFrame = -1L
        private var lastSample = -1L
        private var confirmed = false
        fun ready(now: Long, playingTarget: Boolean, frame: Long): Boolean {
            if (confirmed) return false
            if (!playingTarget || frame < 0L || (lastSample >= 0 && now - lastSample > 350L) ||
                frame <= lastFrame) since = -1L
            lastFrame = frame
            lastSample = now
            if (!playingTarget || frame < 0L) return false
            if (since < 0L) since = now
            if (now - since < 420L) return false
            confirmed = true
            return true
        }
    }
}
