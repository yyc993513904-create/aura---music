package com.taka.auravinyl.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null,
    val words: List<TimedWord> = emptyList(),
    val endMs: Long? = null,
)

/** Absolute track time in ms and a half-open UTF-16 range in the displayed original. */
data class TimedWord(val startMs: Long, val endMs: Long, val from: Int, val until: Int)

data class LyricsPayload(
    val trackKey: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val isInstrumental: Boolean,
    val source: String = "LRCLIB",
)

data class CatalogTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String,
    val previewUrl: String? = null,
    val spotifyUri: String? = null,
    val source: String = "Apple",
    val localUri: String? = null,
)

data class MusicVideoItem(
    val id: String,
    val title: String,
    val author: String,
    val durationText: String,
    val thumbnailUrl: String,
    val provider: String, // "bilibili" or "itunes"
    val directUrl: String? = null,
    val bvid: String? = null,
    val viewCountText: String = "",
)

data class ResolvedVideoStream(
    val url: String,
    val headers: Map<String, String>,
    val qualityLabel: String,
    val title: String,
    val audioUrl: String? = null,
    val qn: Int = 64,
    val availableQualities: List<Pair<Int, String>> = emptyList(),
    val resolvedAtMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(ttlMs: Long = 45 * 60_000L): Boolean =
        System.currentTimeMillis() - resolvedAtMs > ttlMs
}

data class SpotifyCuratedPlaylist(
    val playlistId: String,
    val title: String,
    val subtitle: String,
    val accentHex: Long,
    val secondaryHex: Long,
)

data class SpotifyPlaylistDetail(
    val playlistId: String,
    val name: String,
    val coverUrl: String?,
    val tracks: List<CatalogTrack>,
)

object MusicCatalogRepository {
    private const val TAG = "AuraCatalog"
    private const val UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val lyricsHeaders = mapOf(
        "User-Agent" to "Starstring v2.0.13 (https://github.com/yyc993513904-create/aura---music)"
    )
    // A media ID may arrive before credits and duration, and can survive a
    // metadata correction. A line-only result must not mask the corrected query.
    private data class LyricRequest(val title: String, val artist: String, val album: String, val duration: Long, val provider: String, val mediaId: String)
    private data class CachedLyrics(val request: LyricRequest, val payload: LyricsPayload, val expires: Long)
    private val lyricsCache = android.util.LruCache<String, CachedLyrics>(16)
    private val artworkUrlCache = ConcurrentHashMap<String, String>()
    private val spotifyTrackArtCache = ConcurrentHashMap<String, String>()
    private val mvSearchCache = ConcurrentHashMap<String, List<MusicVideoItem>>()
    private val mvStreamCache = ConcurrentHashMap<String, ResolvedVideoStream>()
    private val playlistCache = ConcurrentHashMap<String, SpotifyPlaylistDetail>()
    private val audioStreamCache = ConcurrentHashMap<String, ResolvedVideoStream>()
    private val translationCache = ConcurrentHashMap<String, List<String>>()
    private val channelCache = ConcurrentHashMap<Int, List<CatalogTrack>>()

    @Volatile
    private var biliCookie: String? = null

    val curatedPlaylists: List<SpotifyCuratedPlaylist> = listOf(
        SpotifyCuratedPlaylist("37i9dQZF1DXcBWIGoYBM5M", "Today's Top Hits", "全球最热流行金曲", 0xFFE11D48, 0xFF7C3AED),
        SpotifyCuratedPlaylist("37i9dQZF1DWWQRwui0ExPn", "lofi beats", "深夜专注 · 氛围节拍", 0xFF0EA5E9, 0xFF1D4ED8),
        SpotifyCuratedPlaylist("37i9dQZF1DWT8aqnwgRt92", "Anime Now", "日系 ACG · 动画原声", 0xFFEC4899, 0xFF6366F1),
        SpotifyCuratedPlaylist("37i9dQZF1DXdfOcg1fm0VG", "Game Soundtracks", "电影游戏史诗配乐", 0xFF14B8A6, 0xFF0369A1),
        SpotifyCuratedPlaylist("37i9dQZF1DX4SBhb3fqCJd", "RNB X", "灵魂律动 · 丝滑 R&B", 0xFF8B5CF6, 0xFFBE185D),
        SpotifyCuratedPlaylist("37i9dQZF1DX0SM0LYsmbMT", "Jazz Vibes", "深夜爵士 · 轻奢微醺", 0xFFF59E0B, 0xFF9A3412),
        SpotifyCuratedPlaylist("37i9dQZF1DX4dyzvuaRJ0n", "mint", "电子节拍 · 空间声场", 0xFF10B981, 0xFF0F766E),
        SpotifyCuratedPlaylist("37i9dQZF1DX4JAvHpjipBk", "New Music Friday", "全球新歌首发精选", 0xFF6366F1, 0xFF9333EA),
    )

    // --- Recent searches persistence ---

    fun getRecentSearches(context: Context): List<String> {
        val prefs = context.getSharedPreferences("aura_music_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString("recent_searches", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("||").filter { it.isNotBlank() }.take(8)
    }

    fun addRecentSearch(context: Context, query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val cur = getRecentSearches(context).filterNot { it.equals(clean, ignoreCase = true) }
        val updated = (listOf(clean) + cur).take(8)
        context.getSharedPreferences("aura_music_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("recent_searches", updated.joinToString("||"))
            .apply()
    }

    // --- Official Spotify Embed Playlist Parser (cover + full track list with real spotify:track URIs!) ---

    suspend fun fetchSpotifyPlaylistDetail(playlistId: String): SpotifyPlaylistDetail? {
        playlistCache[playlistId]?.let { return it }

        return withContext(Dispatchers.IO) {
            val html = httpGet("https://open.spotify.com/embed/playlist/$playlistId") ?: return@withContext null
            val markerStart = "<script id=\"__NEXT_DATA__\" type=\"application/json\">"
            val sIdx = html.indexOf(markerStart)
            if (sIdx < 0) return@withContext null
            val jsonStart = sIdx + markerStart.length
            val jsonEnd = html.indexOf("</script>", jsonStart)
            if (jsonEnd < 0) return@withContext null
            val jsonStr = html.substring(jsonStart, jsonEnd)

            val detail = runCatching {
                val root = JSONObject(jsonStr)
                val entity = root.getJSONObject("props")
                    .getJSONObject("pageProps")
                    .getJSONObject("state")
                    .getJSONObject("data")
                    .getJSONObject("entity")
                val name = entity.optString("name").ifBlank { "Spotify Playlist" }
                val coverSources = entity.optJSONObject("coverArt")?.optJSONArray("sources")
                val coverUrl = if (coverSources != null && coverSources.length() > 0) {
                    coverSources.getJSONObject(0).optString("url").ifBlank { null }
                } else null

                val arr = entity.optJSONArray("trackList") ?: JSONArray()
                val tracks = mutableListOf<CatalogTrack>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val uri = o.optString("uri")
                    val title = o.optString("title")
                    if (title.isBlank()) continue
                    val subtitle = o.optString("subtitle").replace('\u00A0', ' ')
                    val dur = o.optLong("duration", 0L)
                    tracks.add(
                        CatalogTrack(
                            id = uri.ifBlank { "sp_${playlistId}_$i" },
                            title = title,
                            artist = subtitle,
                            album = name,
                            durationMs = dur,
                            // Leave blank so UI lazily resolves each track's OWN official album cover via Spotify oEmbed!
                            artworkUrl = "",
                            spotifyUri = uri.ifBlank { null },
                            source = "Spotify"
                        )
                    )
                }
                SpotifyPlaylistDetail(
                    playlistId = playlistId,
                    name = name,
                    coverUrl = coverUrl,
                    tracks = tracks
                )
            }.getOrNull()

            if (detail != null) {
                playlistCache[playlistId] = detail
            }
            detail
        }
    }

    // --- Official per-track Spotify Album Artwork resolver (zero-auth oEmbed -> 640px HD CDN) ---

    suspend fun resolveSpotifyTrackArtwork(spotifyUri: String?): String? {
        if (spotifyUri.isNullOrBlank() || !spotifyUri.startsWith("spotify:track:")) return null
        val trackId = spotifyUri.substringAfterLast(":").trim()
        if (trackId.isBlank()) return null
        spotifyTrackArtCache[trackId]?.let { return it.ifBlank { null } }


        return withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode("https://open.spotify.com/track/$trackId", "UTF-8")
            val body = httpGet("https://open.spotify.com/oembed?url=$encoded")
            val url = body?.let {
                runCatching {
                    val thumb = JSONObject(it).optString("thumbnail_url").trim()
                    if (thumb.isNotBlank()) {
                        // Upgrade 300px oEmbed thumb to 640px crisp Spotify CDN artwork
                        thumb.replace("ab67616d00001e02", "ab67616d0000b273")
                    } else null
                }.getOrNull()
            }
            if (!url.isNullOrBlank()) {
                spotifyTrackArtCache[trackId] = url
                url
            } else {
                spotifyTrackArtCache[trackId] = ""
                null
            }
        }
    }

    // --- High-res artwork upgrade ---

    suspend fun lookupHighResArtworkUrl(title: String, artist: String, album: String): String? {
        if (title.isBlank()) return null
        val key = "$title|$artist|$album"
        artworkUrlCache[key]?.let { return it.ifBlank { null } }


        return withContext(Dispatchers.IO) {
            val cleanTitle = cleanTrackName(title)
            val primaryArtist = artist.split(",", "、", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
            val query = listOf(cleanTitle, primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
            val encoded = URLEncoder.encode(query, "UTF-8")

            val urlsToTry = listOf(
                "https://itunes.apple.com/search?term=$encoded&entity=song&limit=3&country=HK",
                "https://itunes.apple.com/search?term=$encoded&entity=song&limit=3&country=US",
            )
            for (endpoint in urlsToTry) {
                val body = httpGet(endpoint) ?: continue
                val found = runCatching {
                    val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching null
                    if (arr.length() == 0) return@runCatching null
                    val best = arr.getJSONObject(0)
                    val art = best.optString("artworkUrl100")
                    if (art.isNotBlank()) art.replace("100x100bb", "1000x1000bb") else null
                }.getOrNull()
                if (!found.isNullOrBlank()) {
                    artworkUrlCache[key] = found
                    return@withContext found
                }
            }
            artworkUrlCache[key] = ""
            null
        }
    }

    // --- Clean Synced Lyrics (LRCLIB with strict anti-garbage bilingual filtering) ---

    // A recording has one clock. Race providers independently; publish a first
    // usable view while the other is loading, then select a whole sheet once.
    suspend fun fetchLyrics(
        trackKey:String, title:String, artist:String, album:String, durationMs:Long,
        source:String="", mediaId:String="", onReady: (LyricsPayload) -> Unit = {}
    ):LyricsPayload = coroutineScope {
        val request=LyricRequest(title.trim(),artist.trim(),album.trim(),durationMs,source,mediaId)
        val cached=lyricsCache.get(trackKey)
        if(cached?.request==request && cached.expires>android.os.SystemClock.elapsedRealtime())
            return@coroutineScope cached.payload
        val empty=LyricsPayload(trackKey, emptyList(),false,false)
        if(title.isBlank())return@coroutineScope empty
        val inbox=Channel<List<LyricsPayload>>(2)
        fun query(job:suspend ()->List<LyricsPayload>){
            launch(Dispatchers.IO) {
                val result=try { job() }
                    catch(e:CancellationException){throw e}
                    catch(_:Exception){emptyList()}
                inbox.send(result)
            }
        }
        query { fetchLrc(trackKey,title,artist,album,durationMs) }
        query {
            val task=currentCoroutineContext()
            val deadline=android.os.SystemClock.elapsedRealtime()+7500L
            AmllCatalog.fetch(trackKey,title,artist,album,durationMs,source,mediaId){url->
                task.ensureActive()
                val left=deadline-android.os.SystemClock.elapsedRealtime()
                if(left<300L)null else httpGet(url,lyricsHeaders,2_000_000,minOf(3600,left.toInt()))
            }
        }
        val first=inbox.receive()
        val immediate=withContext(Dispatchers.Default){ LyricChoice.choose(first) }
        if(immediate!=null && immediate.isSynced && immediate.lines.isNotEmpty())onReady(immediate)
        val second=inbox.receive()
        val chosen=withContext(Dispatchers.Default){
            // Stable tie order, independent of network arrival.
            LyricChoice.choose((first+second).sortedBy { if(it.source=="LRCLIB")0 else 1 }) ?: empty
        }
        currentCoroutineContext().ensureActive()
        Log.i("WordPulse","selection="+chosen.source+" rows="+chosen.lines.size+
            " timedRows="+chosen.lines.count{it.words.isNotEmpty()}+" tokens="+chosen.lines.sumOf{it.words.size}+
            " lr="+(first+second).count{it.source=="LRCLIB"}+" amll="+(first+second).count{it.source=="AMLL"})
        if(chosen.lines.isNotEmpty() || chosen.isInstrumental){
            val ttl=if(chosen.lines.any{it.words.isNotEmpty()})900000L else 30000L
            lyricsCache.put(trackKey,CachedLyrics(request,chosen,android.os.SystemClock.elapsedRealtime()+ttl))
        }
        chosen
    }

    private suspend fun fetchLrc(trackKey:String,title:String,artist:String,album:String,durationMs:Long):
        List<LyricsPayload> = coroutineScope {
            val cleanTitle = LrclibWords.searchTitle(title)
            val cleanArtist = LrclibWords.primaryArtist(artist)
            val durSec = (durationMs / 1000L).toInt()

            val candidates = mutableListOf<JSONObject>()

            // 1. Exact endpoint
            val exactParams = buildString {
                append("track_name=").append(URLEncoder.encode(title.trim(), "UTF-8"))
                if (cleanArtist.isNotBlank()) {
                    append("&artist_name=").append(URLEncoder.encode(cleanArtist, "UTF-8"))
                }
                if (album.isNotBlank()) {
                    append("&album_name=").append(URLEncoder.encode(album, "UTF-8"))
                }
                if (durSec > 10) {
                    append("&duration=").append(durSec)
                }
            }
            val exact=async(Dispatchers.IO){httpGet("https://lrclib.net/api/get?$exactParams",lyricsHeaders,2_000_000,4600)}
            val q = URLEncoder.encode("$cleanTitle $cleanArtist".trim(), "UTF-8")
            val broad=async(Dispatchers.IO){httpGet("https://lrclib.net/api/search?q=$q",lyricsHeaders,4_000_000,4600)}
            exact.await()?.let { body ->
                runCatching {
                    val o = JSONObject(body)
                    if (!o.has("statusCode") || o.optInt("statusCode") < 400) {
                        candidates.add(o)
                    }
                }
            }

            // 2. Search endpoint (often has cleaner non-bilingual synced versions!)
            broad.await()?.let { searchBody ->
                runCatching {
                    val arr = JSONArray(searchBody)
                    for (i in 0 until minOf(arr.length(), 20)) {
                        arr.optJSONObject(i)?.let { candidates.add(it) }
                    }
                }
            }

            var bestObj: JSONObject? = null
            val clocks=mutableListOf<Pair<Int,LyricsPayload>>()
            var bestScore = Int.MIN_VALUE
            for (o in candidates) {
                val synced = o.lyricField("syncedLyrics")
                val plain = o.lyricField("plainLyrics")
                val instr = o.optBoolean("instrumental", false)
                val d = o.optDouble("duration", -1.0)
                val recordedTitle = o.lyricField("trackName").trim()
                // Word sync and syncedLyrics may have entirely different line breaks.
                // Never attach a time by line index or borrow words from another result.
                val words = if (!instr && o.optBoolean("hasWordSync", false) &&
                    LrclibWords.matches(title, artist, album, durationMs, recordedTitle,
                        o.lyricField("artistName"), o.lyricField("albumName"), d)
                ) {
                    val timed = LrclibWords.parse(o.lyricField("lyricsfile"), durationMs, ::sanitizeLyricText)
                    timed.filterIndexed { idx, line -> !isLeadingMetadataLine(line.text, idx) }
                        .ifEmpty { timed }.takeIf { list -> list.any { it.words.isNotEmpty() } }.orEmpty()
                } else emptyList()
                var score = 0
                if (words.isNotEmpty()) score += 300
                else if (synced.isNotBlank()) score += 120
                else if (plain.isNotBlank()) score += 45
                else if (instr) score += 20
                else continue

                // Heavily penalize noisy "| translation" fan-subbed versions!
                val sample = synced.ifBlank { plain }
                val pipeCount = sample.count { it == '|' }
                if (words.isEmpty() && pipeCount >= 3) score -= 110

                if (durSec > 10 && d > 0) {
                    val diff = kotlin.math.abs(d - durSec)
                    if (diff < 3) score += 40
                    else if (diff < 8) score += 20
                    else if (diff > 25) score -= 35
                }
                // Prefer matching titles when there are multiple valid recordings.
                if (recordedTitle.equals(title.trim(), ignoreCase = true)) score += 35
                else if (recordedTitle.equals(cleanTitle, ignoreCase = true)) score += 20
                if (album.isNotBlank() && o.optString("albumName").trim().equals(album.trim(), ignoreCase = true))
                    score += 20
                if (cleanArtist.isNotBlank() &&
                    o.optString("artistName").contains(cleanArtist, ignoreCase = true)
                ) score += 25

                if(words.isNotEmpty()) {
                    clocks+=score to LyricsPayload(trackKey,words,true,false)
                }
                if (score > bestScore) {
                    bestScore = score
                    bestObj = o

                }
            }

            if(clocks.isNotEmpty())clocks.sortedByDescending{it.first}.map{it.second}
            else listOfNotNull(bestObj?.let { parseLrclibObject(trackKey,it) })
    }

    // JSONObject.NULL would otherwise become the literal lyric "null" on Android.
    private fun JSONObject.lyricField(key: String): String = (opt(key) as? String).orEmpty()

    private fun parseLrclibObject(trackKey: String, obj: JSONObject): LyricsPayload? {
        return runCatching {
            val instrumental = obj.optBoolean("instrumental", false)
            val synced = obj.lyricField("syncedLyrics")
            val plain = obj.lyricField("plainLyrics")

            if (synced.isNotBlank()) {
                val lines = parseLrc(synced)
                if (lines.isNotEmpty()) {
                    return@runCatching LyricsPayload(trackKey, lines, isSynced = true, isInstrumental = false)
                }
            }
            if (plain.isNotBlank()) {
                val lines = plain.lines()
                    .map { sanitizeLyricText(it) }
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, txt -> LyricLine(idx * 4000L, txt) }
                if (lines.isNotEmpty()) {
                    return@runCatching LyricsPayload(trackKey, lines, isSynced = false, isInstrumental = false)
                }
            }
            if (instrumental) {
                return@runCatching LyricsPayload(trackKey, emptyList(), isSynced = false, isInstrumental = true)
            }
            null
        }.getOrNull()
    }

    private val lrcRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

    private fun sanitizeLyricText(raw: String): String {
        val trimmed = raw.trim()
        // If a fallback lyric still has "Original | Foreign Translation", keep the clean original phrase
        val pipeIdx = trimmed.indexOf(" | ")
        if (pipeIdx > 0) {
            val right = trimmed.substring(pipeIdx + 3)
            val rightHasCjk = right.any { it.code in 0x4E00..0x9FFF }
            // Keep Chinese translation neatly on a second line; strip non-Chinese clutter (e.g. Spanish)
            return if (rightHasCjk) {
                "${trimmed.substring(0, pipeIdx).trim()}\n${right.trim()}"
            } else {
                trimmed.substring(0, pipeIdx).trim()
            }
        }
        return trimmed
    }

    private val metadataLyricRegex = Regex(
        """^(作词|作曲|编曲|词|曲|演唱|原唱|制作人?|监制|混音|母带|录音|和声|吉他|贝斯|鼓|弦乐|钢琴|出品|发行|统筹|企划|文案|封面|OP|SP|Lyricist|Composer|Arranger|Producer)\s*[:：]""",
        RegexOption.IGNORE_CASE
    )

    private fun isLeadingMetadataLine(text: String, index: Int): Boolean {
        if (index > 7) return false
        val t = text.trim()
        if (t.isBlank()) return true
        if (metadataLyricRegex.containsMatchIn(t)) return true
        if (index <= 1 && t.contains(" - ") && t.length <= 48) return true
        return false
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        raw.lines().forEach { line ->
            val matches = lrcRegex.findAll(line).toList()
            if (matches.isEmpty()) return@forEach
            val text = sanitizeLyricText(line.replace(lrcRegex, ""))
            if (text.isBlank()) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
                }
                result.add(LyricLine(min * 60_000L + sec * 1_000L + ms, text))
            }
        }
        val sorted = result.sortedBy { it.timeMs }
        val filtered = sorted.filterIndexed { idx, line -> !isLeadingMetadataLine(line.text, idx) }
        return filtered.ifEmpty { sorted }
    }

    // --- Batch Bilingual Lyrics Translation (EN/JA/KO -> Natural Chinese) ---

    suspend fun translateLyricsToChinese(trackKey: String, lines: List<LyricLine>): List<LyricLine> {
        if (lines.isEmpty()) return lines
        // Skip only if lyrics are predominantly Chinese AND contain no Japanese kana or Korean hangul
        val sampleText = lines.take(10).joinToString("") { it.text }
        val hasKanaOrHangul = sampleText.any { it.code in 0x3040..0x30FF || it.code in 0xAC00..0xD7AF }
        val cjkCount = sampleText.count { it.code in 0x4E00..0x9FFF }
        if (!hasKanaOrHangul && sampleText.isNotEmpty() && cjkCount.toFloat() / sampleText.length > 0.35f) {
            return lines
        }

        translationCache[trackKey]?.let { cached ->
            if (cached.size == lines.size) {
                return lines.mapIndexed { i, l -> l.copy(translation = cached[i].ifBlank { null }) }
            }
        }

        if (!SourcePolicy.experimentalEnabled) return lines

        return withContext(Dispatchers.IO) {
            val translated = MutableList(lines.size) { "" }
            // Chunk in batches of 18 lines to stay well under URL length limits
            val chunkSize = 18
            var offset = 0
            while (offset < lines.size) {
                val end = minOf(offset + chunkSize, lines.size)
                val slice = lines.subList(offset, end)
                val joined = slice.joinToString("\n") { it.text.replace("\n", " ") }
                val encoded = URLEncoder.encode(joined, "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=zh-CN&dt=t&q=$encoded"
                val body = httpGet(url)
                if (body != null) {
                    runCatching {
                        val root = JSONArray(body)
                        val segments = root.getJSONArray(0)
                        val sb = StringBuilder()
                        for (i in 0 until segments.length()) {
                            sb.append(segments.getJSONArray(i).optString(0))
                        }
                        val outLines = sb.toString().split("\n")
                        for (i in slice.indices) {
                            val zh = outLines.getOrNull(i)?.trim().orEmpty()
                            if (zh.isNotBlank() && !zh.equals(slice[i].text.trim(), ignoreCase = true)) {
                                translated[offset + i] = zh
                            }
                        }
                    }
                }
                offset = end
            }
            if (translated.any { it.isNotBlank() }) {
                translationCache[trackKey] = translated
            }
            lines.mapIndexed { i, l -> l.copy(translation = translated[i].ifBlank { null }) }
        }
    }

    // Motion covers. The picker and automatic selection share the same filter.

    private val canvasBlacklistKeywords = listOf(
        "新闻联播", "央视", "cctv", "新闻频道", "新华社", "人民日报", "新闻", "时政", "快讯",
        "解说", "乐评", "分析", "盘点", "反应", "reaction", "翻唱", "cover", "教程", "教学",
        "弹唱", "钢琴版", "吉他版", "伴奏", "ktv", "消音", "鬼畜", "混剪", "合集", "歌单",
        "循环", "电台", "直播", "切片", "开箱", "测评", "vlog", "剧评", "影评", "攻略", "实况",
        "预告片", "花絮", "采访", "专访", "相声", "小品", "脱口秀", "纪录片"
    )

    private fun normalizeForMatch(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[\\p{Punct}《》【】（）()「」『』·•—–\\-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun hasCjk(text: String): Boolean = text.any { it.code in 0x4E00..0x9FFF || it.code in 0x3040..0x30FF }

    // Match the whole recorded title, not a token from another song. Strip
    // presentation labels, never recording/version qualifiers or locations.
    private val featureLabel = Regex("""(?i)[(（]\s*(?:feat|ft)\.?\s+[^)）]+[)）]""")
    private val endLabel = Regex("""(?i)(?:^|\s+)(?:official (?:music video|video|mv)|music video|官方\s*mv|官方音樂錄影帶|mv|4k|1080p|高清|hd)$""")
    private val startLabel = Regex("""(?i)^(?:official (?:music video|video|mv)|music video|官方\s*mv|官方音樂錄影帶|mv|4k|1080p|高清|hd)\s+""")
    private fun titleMatchesTrack(candidateTitle:String,trackTitle:String,primary:String=""):Boolean{
        fun recorded(name:String)=normalizeForMatch(name.replace(featureLabel," "))
        val wanted=recorded(trackTitle)
        if(wanted.isBlank())return false
        val cand=recorded(candidateTitle)
        if(cand==wanted)return true
        val who=normalizeForMatch(primary)
        var stripped=cand
        repeat(5){
            if(stripped==wanted || (who.isNotBlank() &&
                (stripped=="$who $wanted" || stripped=="$wanted $who")))return true
            val next=stripped.replace(startLabel,"").replace(endLabel,"").trim()
            if(next==stripped)return false
            stripped=next
        }
        return false
    }

    private fun artistMatchesTrack(candidateText: String, rawArtist: String): Boolean {
        val candNorm = normalizeForMatch(candidateText)
        if (candNorm.isBlank() || rawArtist.isBlank()) return false
        val artists = rawArtist.split(",", "、", "&", "feat.", "ft.", "with", "/")
            .map { normalizeForMatch(it) }
            .filter { it.length >= 2 }
        return artists.any { a ->
            if (hasCjk(a)) candNorm.contains(a)
            else Regex("\\b${Regex.escape(a)}\\b").containsMatchIn(candNorm)
        }
    }

    private fun parseDurationSeconds(durText: String): Int {
        val parts = durText.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> -1
        }
    }

    internal suspend fun canvasChoices(title:String,artist:String):List<MusicVideoItem> = coroutineScope {
        val cleanTitle = cleanTrackName(title)
        val primaryArtist = artist.split(",", "、", "&", "feat.", "ft.", "/").firstOrNull()?.trim().orEmpty()
        if (cleanTitle.isBlank() || title == "等待播放曲目" || primaryArtist.isBlank()) return@coroutineScope emptyList()

        val apple = async(Dispatchers.IO) {
            val query = "$cleanTitle $primaryArtist".trim()
            val primaryCountry = if (hasCjk(query)) "HK" else "US"
            val firstList = searchItunesMvs(query, country = primaryCountry)
            if (firstList.isNotEmpty() || primaryCountry == "US") firstList
            else searchItunesMvs(query, country = "US")
        }
        val bili = if (SourcePolicy.bilibiliCanvasEnabled) withContext(Dispatchers.IO) {
            searchBilibiliMvs("$cleanTitle $primaryArtist MV", appendMv = false)
        } else emptyList()
        verifiedCovers(title, primaryArtist, bili, apple.await())
    }

    internal fun verifiedCovers(title:String, primaryArtist:String, bili:List<MusicVideoItem>,
                                apple:List<MusicVideoItem>):List<MusicVideoItem>{
        val verifiedApple = apple.filter { mv ->
            val rawMvTitle = mv.title.substringBefore(" · Official Preview")
            mv.provider=="itunes" && !mv.directUrl.isNullOrBlank() &&
                titleMatchesTrack(rawMvTitle,title,primaryArtist) && artistMatchesTrack(mv.author,primaryArtist)
        }

        val verifiedBili = bili.filter { item ->
            if (item.provider!="bilibili" || item.bvid.isNullOrBlank()) return@filter false
            val combinedLower = "${item.title} ${item.author}".lowercase()
            val blacklisted = canvasBlacklistKeywords.any { kw -> combinedLower.contains(kw) }
            if (blacklisted) return@filter false
            val durSec = parseDurationSeconds(item.durationText)
            if (durSec in 1..59 || durSec > 600) return@filter false
            val hasTitle = titleMatchesTrack(item.title,title,primaryArtist)
            val hasArtist = artistMatchesTrack("${item.title} ${item.author}", primaryArtist)
            val looksLikeMv = combinedLower.contains("mv") || combinedLower.contains("official") ||
                combinedLower.contains("music video") || combinedLower.contains("官方")
            hasTitle && hasArtist && looksLikeMv
        }.sortedByDescending { item ->
            val t = item.title.lowercase()
            var s = 0
            if (t.contains("official") || t.contains("官方")) s += 30
            if (t.contains("mv") || t.contains("music video")) s += 20
            if (t.contains("4k") || t.contains("1080") || t.contains("hd")) s += 10
            s
        }

        return (verifiedBili.take(6) + verifiedApple.take(2)).distinctBy { it.id }
    }

    internal suspend fun resolveCanvasChoice(item: MusicVideoItem): ResolvedVideoStream? {
        if (item.provider=="itunes") return resolveVideoStream(item)
        if (item.provider!="bilibili" || item.directUrl!=null || !SourcePolicy.bilibiliCanvasEnabled) return null
        return resolveTrack(item, preferredQn=64, preferSingleMp4=false, canvasOnly=true)
    }

    // --- 4 Curated Discovery Channels (replaces seasonal Christmas-only chart!) ---

    private suspend fun fetchItunesCuratedQueries(queries: List<String>, perQuery: Int = 4): List<CatalogTrack> = coroutineScope {
        val defs = queries.map { q -> async(Dispatchers.IO) { searchItunesTracks(q).take(perQuery) } }
        val seen = HashSet<String>()
        defs.flatMap { it.await() }.filter { seen.add(it.title.lowercase()) }.take(20)
    }

    suspend fun fetchDiscoveryChannel(channelIndex: Int): List<CatalogTrack> {
        channelCache[channelIndex]?.let { return it }
        val useSpotifyEmbed = SpotifyApiClient.state.value.isConnected
        val result = when (channelIndex) {
            0 -> fetchItunesCuratedQueries(
                listOf("周杰伦 晴天 七里香", "陈奕迅 富士山下 十年", "林俊杰 江南 修炼爱情", "方大同 爱爱爱 特别的人", "陶喆 爱很简单 就是爱你", "邓紫棋 光年之外 泡沫")
            )
            1 -> (if (useSpotifyEmbed) fetchSpotifyPlaylistDetail("37i9dQZF1DXcBWIGoYBM5M")?.tracks?.take(24).orEmpty() else emptyList())
                .ifEmpty {
                    fetchItunesCuratedQueries(
                        listOf("The Weeknd Blinding Lights", "Taylor Swift Cruel Summer", "Bruno Mars Die With A Smile", "Billie Eilish Birds of a Feather", "Coldplay Viva La Vida")
                    )
                }
            2 -> (if (useSpotifyEmbed) fetchSpotifyPlaylistDetail("37i9dQZF1DWT8aqnwgRt92")?.tracks?.take(24).orEmpty() else emptyList())
                .ifEmpty {
                    fetchItunesCuratedQueries(
                        listOf("YOASOBI Idol 夜に駆ける", "Kenshi Yonezu Lemon Kick Back", "Radwimps Sparkle 前前前世", "Aimer 残響散歌", "LiSA 紅蓮華")
                    )
                }
            3 -> (if (useSpotifyEmbed) fetchSpotifyPlaylistDetail("37i9dQZF1DXdfOcg1fm0VG")?.tracks?.take(24).orEmpty() else emptyList())
                .ifEmpty {
                    fetchItunesCuratedQueries(
                        listOf("Hans Zimmer Interstellar Time", "Joe Hisaishi Summer Spirited Away", "Genshin Impact HOYO-MiX", "Hollow Knight Christopher Larkin", "Zelda Breath of the Wild")
                    )
                }
            else -> fetchTrendingTracks()
        }
        if (result.isNotEmpty()) {
            channelCache[channelIndex] = result
        }
        return result
    }

    // --- Full-song direct audio stream resolver for in-app search playback ---

    suspend fun resolveFullAudioStream(title: String, artist: String): ResolvedVideoStream? {
        if (!SourcePolicy.experimentalEnabled) return null
        Log.i(TAG, "resolveFullAudioStream invoked")
        val key = "${title.trim()}|${artist.trim()}"
        audioStreamCache[key]?.takeIf { !it.isExpired() }?.let { return it }
        val cleanTitle = cleanTrackName(title)
        val cleanArtist = artist.split(",", "、", "&").firstOrNull()?.trim().orEmpty()
        val query = "$cleanTitle $cleanArtist".trim()
        val items = withContext(Dispatchers.IO) { searchBilibiliMvs(query, appendMv = false) }
        // Prefer clean audio / official MV / Hi-Res uploads between 1:30 and 9:00
        val sorted = items.sortedByDescending { item ->
            var s = 0
            val t = item.title.lowercase()
            if (t.contains("hi-res") || t.contains("无损") || t.contains("官方") || t.contains("official") || t.contains("audio")) s += 30
            if (t.contains("纯享") || t.contains("完整") || t.contains("mv")) s += 15
            if (t.contains("翻唱") || t.contains("cover") || t.contains("钢琴") || t.contains("教程") || t.contains("解析")) s -= 40
            if (t.contains(cleanTitle.lowercase())) s += 25
            s
        }
        for (candidate in sorted.take(3)) {
            // Always request progressive MP4 for MediaPlayer direct audio so logged-in Bilibili
            // users never receive a silent video-only DASH .m4s track!
            val stream = resolveVideoStream(candidate, preferredQn = 64, preferSingleMp4 = true)
            if (stream != null) {
                audioStreamCache[key] = stream
                return stream
            }
        }
        return null
    }

    // --- Song search (iTunes + Deezer merged) ---

    suspend fun searchTracks(query: String): List<CatalogTrack> = coroutineScope {
        val clean = query.trim()
        if (clean.isBlank()) return@coroutineScope emptyList()

        val itunesDef = async(Dispatchers.IO) { searchItunesTracks(clean) }
        val deezerDef = async(Dispatchers.IO) { searchDeezerTracks(clean) }

        val primary = itunesDef.await()
        val secondary = deezerDef.await()

        val seen = HashSet<String>()
        val merged = mutableListOf<CatalogTrack>()
        for (item in primary + secondary) {
            val key = "${item.title.lowercase().trim()}|${item.artist.lowercase().take(12)}"
            if (seen.add(key)) {
                merged.add(item)
            }
        }
        merged.take(24)
    }

    suspend fun fetchTrendingTracks(): List<CatalogTrack> = withContext(Dispatchers.IO) {
        val body = httpGet("https://api.deezer.com/chart/0/tracks?limit=18") ?: return@withContext emptyList()
        runCatching {
            val data = JSONObject(body).optJSONArray("data") ?: return@runCatching emptyList()
            val list = mutableListOf<CatalogTrack>()
            for (i in 0 until data.length()) {
                val o = data.getJSONObject(i)
                val artistObj = o.optJSONObject("artist")
                val albumObj = o.optJSONObject("album")
                val cover = albumObj?.optString("cover_xl").orEmpty()
                    .ifBlank { albumObj?.optString("cover_big").orEmpty() }
                list.add(
                    CatalogTrack(
                        id = "dz_${o.optLong("id")}",
                        title = o.optString("title"),
                        artist = artistObj?.optString("name").orEmpty(),
                        album = albumObj?.optString("title").orEmpty(),
                        durationMs = o.optLong("duration") * 1000L,
                        artworkUrl = cover,
                        previewUrl = o.optString("preview").ifBlank { null },
                        source = "Global Top"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun searchItunesTracks(query: String): List<CatalogTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val hasCjk = query.any { it.code in 0x4E00..0x9FFF || it.code in 0x3040..0x30FF }
        val country = if (hasCjk) "HK" else "US"
        val body = httpGet("https://itunes.apple.com/search?term=$encoded&entity=song&limit=18&country=$country")
            ?: return emptyList()
        return runCatching {
            val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            val list = mutableListOf<CatalogTrack>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = o.optString("trackName")
                if (title.isBlank()) continue
                val art = o.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                list.add(
                    CatalogTrack(
                        id = "it_${o.optLong("trackId")}",
                        title = title,
                        artist = o.optString("artistName"),
                        album = o.optString("collectionName"),
                        durationMs = o.optLong("trackTimeMillis"),
                        artworkUrl = art,
                        previewUrl = o.optString("previewUrl").ifBlank { null },
                        source = "Apple"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun searchDeezerTracks(query: String): List<CatalogTrack> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://api.deezer.com/search?q=$encoded&limit=12") ?: return emptyList()
        return runCatching {
            val arr = JSONObject(body).optJSONArray("data") ?: return@runCatching emptyList()
            val list = mutableListOf<CatalogTrack>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = o.optString("title")
                if (title.isBlank()) continue
                val artistObj = o.optJSONObject("artist")
                val albumObj = o.optJSONObject("album")
                val cover = albumObj?.optString("cover_big").orEmpty()
                    .ifBlank { albumObj?.optString("cover_medium").orEmpty() }
                list.add(
                    CatalogTrack(
                        id = "dz_${o.optLong("id")}",
                        title = title,
                        artist = artistObj?.optString("name").orEmpty(),
                        album = albumObj?.optString("title").orEmpty(),
                        durationMs = o.optLong("duration") * 1000L,
                        artworkUrl = cover,
                        previewUrl = o.optString("preview").ifBlank { null },
                        source = "Deezer"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    // --- Music Video Engine (Bilibili Full HD MP4 + iTunes MV Fallback) ---

    suspend fun searchMusicVideos(query: String): List<MusicVideoItem> = coroutineScope {
        val clean = query.trim()
        if (clean.isBlank()) return@coroutineScope emptyList()
        mvSearchCache[clean]?.let { return@coroutineScope it }

        val itunesDef = async(Dispatchers.IO) { searchItunesMvs(clean) }
        val bili = if (SourcePolicy.bilibiliMvEnabled) {
            async(Dispatchers.IO) { searchBilibiliMvs(clean, appendMv = true) }
                .await()
                .filterNot { item ->
                    val low = "${item.title} ${item.author}".lowercase()
                    low.contains("新闻联播") || low.contains("央视新闻") || low.contains("新闻频道")
                }
        } else {
            emptyList()
        }
        val itunes = itunesDef.await()
        // Retain Apple previews for manual selection, even on a full page of duplicates.
        val combined = (bili.distinctBy { it.id }.take(12) + itunes.distinctBy { it.id }).take(16)
        if (combined.isNotEmpty() && (!SourcePolicy.bilibiliMvEnabled || bili.isNotEmpty())) {
            mvSearchCache[clean] = combined
        }
        combined
    }

    fun clearVideoStreamCache() {
        mvStreamCache.clear()
        audioStreamCache.clear()
    }

    private fun ensureBiliCookie(): String {
        val managed = BilibiliAuthManager.getCookieHeaderBlocking()
        if (managed.isNotBlank()) return managed
        biliCookie?.let { return it }
        return runCatching {
            val conn = (URL("https://www.bilibili.com/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", UA)
            }
            try {
                conn.responseCode
                val cookies = conn.headerFields["Set-Cookie"]
                    ?.mapNotNull { it.substringBefore(";").trim().takeIf { c -> c.contains("=") } }
                    .orEmpty()
                val joined = cookies.joinToString("; ")
                if (joined.isNotBlank()) biliCookie = joined
                joined
            } finally {
                conn.disconnect()
            }
        }.getOrDefault("")
    }

    private fun searchBilibiliMvs(query: String, appendMv: Boolean): List<MusicVideoItem> {
        val cookie = ensureBiliCookie()
        val kw = if (!appendMv || query.contains("MV", ignoreCase = true) || query.contains("Live", ignoreCase = true)) {
            query
        } else {
            "$query MV"
        }
        val encoded = URLEncoder.encode(kw, "UTF-8")
        val url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=1&page_size=12"
        val body = httpGet(
            url,
            headers = mapOf(
                "Cookie" to cookie,
                "Referer" to "https://www.bilibili.com/",
                "User-Agent" to UA
            )
        ) ?: return emptyList()

        return runCatching {
            val obj = JSONObject(body)
            if (obj.optInt("code") != 0) return@runCatching emptyList()
            val arr = obj.optJSONObject("data")?.optJSONArray("result") ?: return@runCatching emptyList()
            val list = mutableListOf<MusicVideoItem>()
            for (i in 0 until arr.length()) {
                val it = arr.getJSONObject(i)
                val bvid = it.optString("bvid")
                if (!bvid.matches(Regex("BV[A-Za-z0-9]{10}"))) continue
                val rawTitle = it.optString("title")
                    .replace(Regex("<[^>]+>"), "")
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replace("&#x27;", "'")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .trim()
                val pic = it.optString("pic").let { p -> if (p.startsWith("//")) "https:$p" else p }
                val play = it.optLong("play", 0L)
                val playText = when {
                    play >= 10000 -> String.format("%.1f万播放", play / 10000.0)
                    play > 0 -> "${play}播放"
                    else -> ""
                }
                val rawDur = it.optString("duration")
                val normDur = rawDur.split(":").mapIndexed { idx, part ->
                    val n = part.trim().toIntOrNull()
                    if (n == null) part.trim()
                    else if (idx == 0) n.toString()
                    else String.format("%02d", n)
                }.joinToString(":")
                list.add(
                    MusicVideoItem(
                        id = "bili_$bvid",
                        title = rawTitle,
                        author = it.optString("author"),
                        durationText = normDur,
                        thumbnailUrl = pic,
                        provider = "bilibili",
                        bvid = bvid,
                        viewCountText = playText
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun searchItunesMvs(query: String, country: String = "US"): List<MusicVideoItem> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("https://itunes.apple.com/search?term=$encoded&entity=musicVideo&limit=6&country=$country")
            ?: return emptyList()
        return runCatching {
            val arr = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            val list = mutableListOf<MusicVideoItem>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val preview = o.optString("previewUrl")
                if (preview.isBlank()) continue
                val art = o.optString("artworkUrl100").replace("100x100bb", "600x600bb")
                val ms = o.optLong("trackTimeMillis")
                val mins = ms / 60000
                val secs = (ms / 1000) % 60
                list.add(
                    MusicVideoItem(
                        id = "itmv_${o.optLong("trackId")}",
                        title = "${o.optString("trackName")} · Official Preview",
                        author = o.optString("artistName"),
                        durationText = String.format("%d:%02d", mins, secs),
                        thumbnailUrl = art,
                        provider = "itunes",
                        directUrl = preview,
                        viewCountText = "Apple MV"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun biliQualityLabel(qn: Int): String = when {
        qn >= 120 -> "4K 超清"
        qn >= 116 -> "1080P 60帧"
        qn >= 112 -> "1080P+ 高码率"
        qn >= 80 -> "1080P 高清"
        qn >= 64 -> "720P 高清"
        qn >= 32 -> "480P"
        else -> "HD"
    }

    suspend fun resolveVideoStream(
        item: MusicVideoItem,
        preferredQn: Int = 120,
        preferSingleMp4: Boolean = false,
    ): ResolvedVideoStream? = resolveTrack(item, preferredQn, preferSingleMp4, canvasOnly=false)

    private suspend fun resolveTrack(item:MusicVideoItem, preferredQn:Int, preferSingleMp4:Boolean,
                                     canvasOnly:Boolean):ResolvedVideoStream? {
        val allowBili = if (canvasOnly) SourcePolicy.bilibiliCanvasEnabled else SourcePolicy.bilibiliMvEnabled
        if (item.provider == "bilibili" && !allowBili) return null
        val authKey = if (BilibiliAuthManager.isLoggedIn()) "u" else "g"
        val cacheKey = "${item.id}_${authKey}_${preferredQn}_${preferSingleMp4}_$canvasOnly"
        mvStreamCache[cacheKey]?.takeIf { !it.isExpired() }?.let { return it }
        if (!item.directUrl.isNullOrBlank()) {
            val res = ResolvedVideoStream(
                url = item.directUrl,
                headers = mapOf("User-Agent" to UA),
                qualityLabel = "Apple HD",
                title = item.title
            )
            mvStreamCache[cacheKey] = res
            return res
        }
        if (!allowBili || item.provider != "bilibili") return null
        val bvid = item.bvid ?: return null

        return withContext(Dispatchers.IO) {
            val cookie = ensureBiliCookie()
            val hdrs = mapOf(
                "Cookie" to cookie,
                "Referer" to "https://www.bilibili.com/",
                "User-Agent" to UA
            )
            val pageBody = httpGet("https://api.bilibili.com/x/player/pagelist?bvid=$bvid", hdrs)
                ?: return@withContext null
            val cid = runCatching {
                JSONObject(pageBody).optJSONArray("data")?.getJSONObject(0)?.optLong("cid") ?: 0L
            }.getOrDefault(0L)
            if (cid <= 0L) return@withContext null

            // Ask for a single silent DASH representation, capped at 720p.
            // No mixed MP4 fallback, no separate audio request or playback owner.
            if (canvasOnly) {
                val body = httpGet(
                    "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=$preferredQn&fnval=16", hdrs
                ) ?: return@withContext null
                return@withContext parseBiliDashStream(body, item.title, preferredQn, videoOnly=true)
            }
            // 1. Use Bilibili DASH when logged in (unlocks 1080P / 1080P+ / 1080P60 / 4K).
            // Guests get capped at 480P on DASH, whereas html5 durl gives crisp 720P!
            if (!preferSingleMp4 && BilibiliAuthManager.isLoggedIn()) {
                val dashBody = httpGet(
                    "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=$preferredQn&fnval=4048&fourk=1",
                    hdrs
                )
                val dashResolved = dashBody?.let { parseBiliDashStream(it, item.title, preferredQn) }
                if (dashResolved != null) {
                    mvStreamCache[cacheKey] = dashResolved
                    Log.i(TAG, "Resolved Bilibili DASH -> ${dashResolved.qualityLabel} (qn=${dashResolved.qn}, avail=${dashResolved.availableQualities.map { it.first }})")
                    return@withContext dashResolved
                }
            }

            // 2. Crisp progressive MP4 (720P for guests, or reliable fallback if DASH unavailable)
            val playBody = httpGet(
                "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=80&fnval=1&platform=html5&high_quality=1",
                hdrs
            ) ?: return@withContext null

            val resolved = runCatching {
                val root = JSONObject(playBody)
                if (root.optInt("code") != 0) return@runCatching null
                val data = root.optJSONObject("data") ?: return@runCatching null
                val durl = data.optJSONArray("durl") ?: return@runCatching null
                if (durl.length() == 0) return@runCatching null
                val d0 = durl.getJSONObject(0)
                val streamUrl = pickBestBiliCdnUrl(d0.optString("url"), d0.optJSONArray("backup_url"))
                if (streamUrl.isBlank()) return@runCatching null
                val qn = data.optInt("quality", 64)
                ResolvedVideoStream(
                    url = streamUrl,
                    headers = mapOf(
                        "Referer" to "https://www.bilibili.com/",
                        "Origin" to "https://www.bilibili.com",
                        "User-Agent" to UA
                    ),
                    qualityLabel = biliQualityLabel(qn),
                    title = item.title,
                    qn = qn,
                    availableQualities = listOf(qn to biliQualityLabel(qn))
                )
            }.getOrNull()

            if (resolved != null) {
                mvStreamCache[cacheKey] = resolved
                Log.i(TAG, "Resolved Bilibili MP4 -> ${resolved.qualityLabel} (qn=${resolved.qn})")
            } else {
                Log.w(TAG, "Failed to resolve Bilibili playurl")
            }
            resolved
        }
    }

    /**
     * Prefers reliable official upos CDN mirrors over P2P mcdn.bilivideo.cn edges that frequently reject ExoPlayer with 403.
     */
    private fun pickBestBiliCdnUrl(primary: String, backups: JSONArray?): String {
        val candidates = buildList {
            if (primary.isNotBlank()) add(primary)
            if (backups != null) {
                for (i in 0 until backups.length()) {
                    val u = backups.optString(i)
                    if (u.isNotBlank()) add(u)
                }
            }
        }
        return candidates.firstOrNull { !it.contains("mcdn.bilivideo", ignoreCase = true) && !it.contains("szbdyd.com", ignoreCase = true) }
            ?: candidates.firstOrNull().orEmpty()
    }

    private fun parseBiliDashStream(body: String, title: String, preferredQn: Int, videoOnly:Boolean=false): ResolvedVideoStream? {
        return runCatching {
            val root = JSONObject(body)
            if (root.optInt("code") != 0) return@runCatching null
            val data = root.optJSONObject("data") ?: return@runCatching null
            val dash = data.optJSONObject("dash") ?: return@runCatching null
            val videos = dash.optJSONArray("video") ?: return@runCatching null
            if (videos.length() == 0) return@runCatching null

            data class DashTrack(val id: Int, val codecId: Int, val bandwidth: Long, val url: String)

            val allVideos = mutableListOf<DashTrack>()
            for (i in 0 until videos.length()) {
                val v = videos.optJSONObject(i) ?: continue
                val primary = v.optString("baseUrl").ifBlank { v.optString("base_url") }
                val backups = v.optJSONArray("backupUrl") ?: v.optJSONArray("backup_url")
                val url = pickBestBiliCdnUrl(primary, backups)
                if (url.isBlank()) continue
                allVideos.add(
                    DashTrack(
                        id = v.optInt("id", 64),
                        codecId = v.optInt("codecid", 7),
                        bandwidth = v.optLong("bandwidth", 0L),
                        url = url
                    )
                )
            }
            if (allVideos.isEmpty()) return@runCatching null

            // Prefer AVC (7) & HEVC (12) for smooth Snapdragon XR hardware decode; avoid AV1 (13) unless only choice
            val hwVideos = allVideos.filter { it.codecId == 7 || it.codecId == 12 }.ifEmpty { allVideos }
            val availableQns = hwVideos.map { it.id }.distinct().sortedDescending()
            val chosenQn = availableQns.firstOrNull { it <= preferredQn }
                ?: if (videoOnly) return@runCatching null else availableQns.first()
            val sameQn = hwVideos.filter { it.id == chosenQn }
            val bestVideo = sameQn.sortedWith(
                compareByDescending<DashTrack> { if (chosenQn >= 120) it.codecId == 12 else it.codecId == 7 }
                    .thenByDescending { it.bandwidth }
            ).first()

            val audios = if (videoOnly) JSONArray() else dash.optJSONArray("audio") ?: return@runCatching null
            var bestAudioUrl = ""
            var bestAudioBw = -1L
            for (i in 0 until audios.length()) {
                val a = audios.optJSONObject(i) ?: continue
                val primary = a.optString("baseUrl").ifBlank { a.optString("base_url") }
                val backups = a.optJSONArray("backupUrl") ?: a.optJSONArray("backup_url")
                val url = pickBestBiliCdnUrl(primary, backups)
                val bw = a.optLong("bandwidth", 0L)
                if (url.isNotBlank() && bw > bestAudioBw) {
                    bestAudioBw = bw
                    bestAudioUrl = url
                }
            }
            if (!videoOnly && bestAudioUrl.isBlank()) return@runCatching null

            val availList = availableQns.map { it to biliQualityLabel(it) }
            ResolvedVideoStream(
                url = bestVideo.url,
                audioUrl = if (videoOnly) null else bestAudioUrl,
                headers = mapOf(
                    "Referer" to "https://www.bilibili.com/",
                    "Origin" to "https://www.bilibili.com",
                    "User-Agent" to UA
                ),
                qualityLabel = biliQualityLabel(chosenQn),
                title = title,
                qn = chosenQn,
                availableQualities = availList
            )
        }.getOrNull()
    }

    private fun cleanTrackName(raw: String): String {
        return raw
            .replace(Regex("\\s*\\((feat\\.|ft\\.|Remaster|Deluxe|Live|Version|Edit|OST|Original)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*-\\s*(Remaster|Live|Single|Radio Edit|Acoustic|20\\d\\d|19\\d\\d).*", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { raw.trim() }
    }

    private fun httpGet(url: String, headers: Map<String, String> = emptyMap(), maxChars: Int? = null, timeoutMs:Int?=null): String? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs ?: 7000
                readTimeout = timeoutMs ?: 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    if (maxChars == null) return@use reader.readText()
                    val buffer = CharArray(8192)
                    val body = StringBuilder()
                    while (true) {
                        val size = reader.read(buffer)
                        if (size < 0) break
                        if (body.length + size > maxChars) return@use null
                        body.append(buffer, 0, size)
                    }
                    body.toString()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
