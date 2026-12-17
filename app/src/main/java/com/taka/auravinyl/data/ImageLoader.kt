package com.taka.auravinyl.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object RemoteImageCache {
    private const val MAX_CACHE_KB = 48 * 1024 // 48MB in-memory LRU cache

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private val failedUrls = ConcurrentHashMap.newKeySet<String>()

    private fun cacheKey(normalized: String, maxDim: Int): String =
        if (maxDim >= 500) "hi_$normalized" else "lo_$normalized"

    private fun normalizeUrl(url: String): String = when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("http://") -> "https://" + url.removePrefix("http://")
        else -> url
    }

    fun get(url: String?, maxDim: Int = 720): Bitmap? {
        if (url.isNullOrBlank()) return null
        val normalized = normalizeUrl(url)
        return cache.get(cacheKey(normalized, maxDim))
            ?: if (maxDim < 500) cache.get("hi_$normalized") else null
    }

    suspend fun load(url: String?, maxDim: Int = 800): Bitmap? {
        if (url.isNullOrBlank()) return null
        val normalized = normalizeUrl(url)
        val key = cacheKey(normalized, maxDim)
        cache.get(key)?.let { return it }
        if (maxDim < 500) cache.get("hi_$normalized")?.let { return it }
        if (failedUrls.contains(normalized)) return null

        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes: ByteArray? = when {
                    normalized.startsWith("asset:///") -> {
                        val ctx = appContext ?: return@runCatching null
                        val assetPath = normalized.removePrefix("asset:///")
                        ctx.assets.open(assetPath).use { it.readBytes() }
                    }
                    normalized.startsWith("content://") -> {
                        val ctx = appContext ?: return@runCatching null
                        val mmr = MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(ctx, Uri.parse(normalized))
                            mmr.embeddedPicture
                        } finally {
                            runCatching { mmr.release() }
                        }
                    }
                    else -> {
                        val conn = (URL(normalized).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 7000
                            readTimeout = 8000
                            instanceFollowRedirects = true
                            setRequestProperty(
                                "User-Agent",
                                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36"
                            )
                            if (normalized.contains("hdslb.com") || normalized.contains("bilibili")) {
                                setRequestProperty("Referer", "https://www.bilibili.com/")
                            }
                        }
                        try {
                            if (conn.responseCode !in 200..299) {
                                failedUrls.add(normalized)
                                return@runCatching null
                            }
                            conn.inputStream.use { it.readBytes() }
                        } finally {
                            conn.disconnect()
                        }
                    }
                }
                if (bytes == null || bytes.isEmpty()) {
                    failedUrls.add(normalized)
                    return@runCatching null
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sampleSize = 1
                val longest = maxOf(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (bmp != null) {
                    cache.put(key, bmp)
                }
                bmp
            }.getOrNull()
        }
    }
}

@Composable
fun rememberRemoteBitmap(url: String?, maxDim: Int = 720): Bitmap? {
    val normalized = remember(url) {
        if (url != null && url.startsWith("//")) "https:$url" else url
    }
    var bitmap by remember(normalized, maxDim) { mutableStateOf(RemoteImageCache.get(normalized, maxDim)) }
    LaunchedEffect(normalized, maxDim) {
        if (normalized.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = RemoteImageCache.get(normalized, maxDim)
        if (cached != null) {
            bitmap = cached
        } else {
            bitmap = RemoteImageCache.load(normalized, maxDim)
        }
    }
    return bitmap
}

/**
 * Resolves a track's OWN official album artwork.
 * If track.artworkUrl is blank (e.g. Spotify Official Curated Playlists from embed endpoint),
 * lazily fetches the track's individual official Spotify album cover via zero-auth oEmbed CDN!
 */
@Composable
fun rememberTrackArtworkBitmap(track: CatalogTrack, maxDim: Int = 240): Bitmap? {
    var resolvedUrl by remember(track.id, track.artworkUrl, track.spotifyUri) {
        mutableStateOf(track.artworkUrl.ifBlank { null })
    }
    LaunchedEffect(track.id, track.artworkUrl, track.spotifyUri) {
        if (track.artworkUrl.isNotBlank()) {
            resolvedUrl = track.artworkUrl
        } else if (!track.spotifyUri.isNullOrBlank()) {
            resolvedUrl = MusicCatalogRepository.resolveSpotifyTrackArtwork(track.spotifyUri)
        }
    }
    return rememberRemoteBitmap(resolvedUrl, maxDim = maxDim)
}
