package com.taka.auravinyl.data

import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer

/** Read only the official AMLL catalogue. The caller owns transport and timeouts. */
internal object AmllCatalog {
    private const val BASE = "https://api.amll.dev/v1/lyrics/"
    private val spotify = Regex("[A-Za-z0-9]{22}")
    private val netease = Regex("[1-9][0-9]{0,17}")
    private val space = Regex("""[\s\p{Z}]+""")
    private val version = Regex(
        """\b(?:live|acoustic|instrumental|remix|edit|remaster(?:ed)?|version|mix|karaoke|unplugged|cover|demo|sped up|slowed)\b|现场|現場|伴奏|翻唱|混音|演唱会|演唱會|加速版|降速版"""
    )

    private data class PlatformId(val field: String, val value: String)

    // A MediaSession ID may also be a local file, an app-specific queue position,
    // or a URI containing private parameters. Never pass such values through.
    private fun platformId(source: String, mediaId: String): PlatformId? {
        val id = mediaId.trim()
        return when (source.removePrefix("D:").lowercase()) {
            "com.spotify.music", "spotify" -> id.removePrefix("spotify:track:")
                .takeIf(spotify::matches)?.let { PlatformId("spotifyId", it) }
            "com.netease.cloudmusic", "netease", "网易云音乐" ->
                id.takeIf(netease::matches)?.let { PlatformId("ncmMusicId", it) }
            else -> null
        }
    }

    private fun key(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)
        .lowercase().replace(space, " ").trim()

    private fun JSONObject.values(field: String): List<String> {
        val values = optJSONArray(field) ?: return emptyList()
        return (0 until minOf(values.length(), 64)).mapNotNull {
            (values.opt(it) as? String)?.takeIf { s -> s.isNotBlank() && s.length <= 512 }
        }
    }

    private data class Query(
        val title: String, val primary: String, val artists: Set<String>, val album: String,
        val durationMs: Long, val platform: PlatformId?
    ) {
        // AMLL stores aliases and credits as arrays, with no guaranteed lead
        // performer order. Every credited artist we know must be accounted for.
        fun match(song: JSONObject, direct: Boolean = false): Boolean {
            val ids = platform?.let { song.values(it.field + "s") }.orEmpty()
            val verified = platform != null && platform.value in ids
            if (!verified && (direct || ids.isNotEmpty())) return false
            val titles = song.values("musicNames")
            val bases = titles.map { key(LrclibWords.searchTitle(it)) }
            if (title !in bases) return false
            if (!verified && bases.any { it != title && version.containsMatchIn(it) }) return false
            val credits = song.values("artistNames").flatMap { LrclibWords.credits("", it) }.map(::key)
            if (primary !in credits) return false
            val guests = titles.filterIndexed { index, _ -> bases[index] == title }
                .flatMap { LrclibWords.credits(it, "") }.map(::key)
            if (!(credits + guests).containsAll(artists)) return false
            val records = song.values("albumNames").map(::key)
            val sameRecord = album.isNotBlank() && album in records
            if (album.isNotBlank() && records.isNotEmpty() && !sameRecord) return false
            return verified || sameRecord || durationMs > 0
        }

        fun validClock(lines: List<LyricLine>): Boolean {
            if (lines.isEmpty() || lines.none { it.words.isNotEmpty() }) return false
            if (durationMs <= 0) return true
            val end = lines.maxOf { maxOf(it.endMs ?: it.timeMs, it.words.lastOrNull()?.endMs ?: 0L) }
            // The last vocal can precede an instrumental outro. It does not
            // supply a recording duration, but can rule out a cut or a preview.
            return end in (durationMs - minOf(durationMs / 3, 60_000L))..(durationMs + 2_500L)
        }
    }

    fun fetch(
        trackKey: String, title: String, artist: String, album: String, durationMs: Long,
        source: String, mediaId: String, read: (String) -> String?
    ): List<LyricsPayload> {
        if (title.length !in 1..512 || artist.length !in 1..512 || album.length > 512) return emptyList()
        val name = LrclibWords.searchTitle(title)
        val primary = LrclibWords.primaryArtist(artist)
        if (name.isBlank() || primary.isBlank()) return emptyList()
        val platform = platformId(source, mediaId)
        if (platform == null && album.isBlank() && durationMs <= 0) return emptyList()
        val query = Query(key(name), key(primary), LrclibWords.credits(title, artist).map(::key).toSet(),
            key(album), durationMs, platform)

        fun request(path: String): JSONObject? {
            // An unavailable detail must not discard a valid earlier candidate.
            val response = try {
                JSONObject(read(BASE + path) ?: return null)
            } catch (_: java.io.IOException) {
                return null
            } catch (_: org.json.JSONException) {
                return null
            }
            return response.takeIf { it.optInt("status", 200) == 200 }?.optJSONObject("data")
        }

        fun candidate(path: String, expected: Long? = null): LyricsPayload? {
            val song = request("get?$path") ?: return null
            if (expected != null && song.optLong("id", -1L) != expected) return null
            if (!query.match(song, direct = expected == null)) return null
            val raw = song.opt("lyrics") as? String ?: return null
            val lines = AmllTtml.parse(raw, durationMs)
            if (!query.validClock(lines)) return null
            return LyricsPayload(trackKey, lines, isSynced = true, isInstrumental = false, source = "AMLL")
        }

        // One request on an ID hit. Otherwise one search and up to two unique
        // detail requests. Revalidate the actual record against the same query.
        if (platform != null) {
            candidate("${platform.field}=${platform.value}")?.let { return listOf(it) }
        }
        fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
        val songs = request("search?musicName=${encode(name)}&artistName=${encode(primary)}")
            ?.optJSONArray("items") ?: return emptyList()
        return (0 until minOf(songs.length(), 50)).asSequence()
            .mapNotNull { songs.optJSONObject(it) }
            .filter { query.match(it) }
            .map { it.optLong("id", -1L) }
            .filter { it in 0L..9_007_199_254_740_991L }
            .distinct().take(2)
            .mapNotNull { candidate("id=$it", it) }
            .toList()
    }
}
