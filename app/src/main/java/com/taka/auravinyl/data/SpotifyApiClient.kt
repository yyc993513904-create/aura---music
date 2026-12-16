package com.taka.auravinyl.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.taka.auravinyl.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class SpotifyUserProfile(
    val id: String,
    val displayName: String,
    val avatarUrl: String?,
    val isPremium: Boolean,
)

data class SpotifyUserPlaylist(
    val id: String,
    val name: String,
    val description: String,
    val coverUrl: String?,
    val trackCount: Int,
    val ownerName: String,
    val uri: String,
)

data class SpotifyAccountState(
    val isConnected: Boolean = false,
    val isAuthenticating: Boolean = false,
    val isLoadingLibrary: Boolean = false,
    val profile: SpotifyUserProfile? = null,
    val userPlaylists: List<SpotifyUserPlaylist> = emptyList(),
    val likedSongs: List<CatalogTrack> = emptyList(),
    val likedTotal: Int = 0,
    val recentlyPlayed: List<CatalogTrack> = emptyList(),
    val topTracks: List<CatalogTrack> = emptyList(),
    val lastError: String = "",
    val customClientId: String = "",
)

sealed class SpotifyConnectResult {
    data object Success : SpotifyConnectResult()
    data object NoActiveDevice : SpotifyConnectResult()
    data object PremiumRequired : SpotifyConnectResult()
    data object Unauthenticated : SpotifyConnectResult()
    data class Error(val message: String) : SpotifyConnectResult()
}

object SpotifyApiClient {
    private const val TAG = "AuraSpotifyApi"
    val DEFAULT_CLIENT_ID: String get() = BuildConfig.DEFAULT_SPOTIFY_CLIENT_ID
    const val REDIRECT_URI = "auramusic://callback"
    private const val PREFS_NAME = "aura_spotify_auth"
    private const val KEY_CUSTOM_CLIENT_ID = "custom_client_id"

    fun getActiveClientId(context: Context): String {
        val custom = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_CLIENT_ID, null)
            ?.trim()
            .orEmpty()
        return custom.ifBlank { DEFAULT_CLIENT_ID }
    }

    fun hasUsableClientId(context: Context): Boolean = getActiveClientId(context).isNotBlank()

    fun setCustomClientId(context: Context, clientId: String) {
        val clean = clientId.trim()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (clean.isBlank()) remove(KEY_CUSTOM_CLIENT_ID) else putString(KEY_CUSTOM_CLIENT_ID, clean)
        }.apply()
        _state.value = _state.value.copy(customClientId = clean)
    }

    private const val SCOPES =
        "user-read-private user-read-email " +
            "playlist-read-private playlist-read-collaborative " +
            "user-library-read user-library-modify " +
            "user-read-recently-played user-top-read " +
            "user-read-playback-state user-modify-playback-state user-read-currently-playing"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenMutex = Mutex()
    private val playlistTracksCache = ConcurrentHashMap<String, List<CatalogTrack>>()
    private val playlistNextOffsetCache = ConcurrentHashMap<String, Int>()
    private val playlistTotalCache = ConcurrentHashMap<String, Int>()

    private val _state = MutableStateFlow(SpotifyAccountState())
    val state: StateFlow<SpotifyAccountState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val refreshToken = prefs.getString("refresh_token", null)
        val accessToken = prefs.getString("access_token", null)
        val cachedName = prefs.getString("profile_name", null)
        val cachedId = prefs.getString("profile_id", null)
        val cachedAvatar = prefs.getString("profile_avatar", null)
        val cachedPremium = prefs.getBoolean("profile_premium", false)
        val savedCustomClientId = prefs.getString(KEY_CUSTOM_CLIENT_ID, null)?.trim().orEmpty()

        if (!refreshToken.isNullOrBlank() || !accessToken.isNullOrBlank()) {
            _state.value = _state.value.copy(
                isConnected = true,
                customClientId = savedCustomClientId,
                profile = if (!cachedName.isNullOrBlank()) {
                    SpotifyUserProfile(
                        id = cachedId.orEmpty(),
                        displayName = cachedName,
                        avatarUrl = cachedAvatar,
                        isPremium = cachedPremium
                    )
                } else null
            )
            ioScope.launch {
                refreshPersonalLibrary(appCtx)
            }
        } else if (savedCustomClientId.isNotBlank()) {
            _state.value = _state.value.copy(customClientId = savedCustomClientId)
        }
    }

    fun buildAuthorizeUrl(context: Context): String {
        val verifier = generateRandomUrlSafe(64)
        val stateParam = generateRandomUrlSafe(24)
        val challenge = sha256Base64Url(verifier)

        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("pending_verifier", verifier)
            .putString("pending_state", stateParam)
            .apply()

        return buildString {
            append("https://accounts.spotify.com/authorize")
            append("?client_id=").append(enc(getActiveClientId(context)))
            append("&response_type=code")
            append("&redirect_uri=").append(enc(REDIRECT_URI))
            append("&code_challenge_method=S256")
            append("&code_challenge=").append(enc(challenge))
            append("&state=").append(enc(stateParam))
            append("&scope=").append(enc(SCOPES))
            append("&show_dialog=false")
        }
    }

    fun startLogin(context: Context): Boolean {
        if (!hasUsableClientId(context)) {
            Log.w(TAG, "No Spotify Client ID configured; user should supply BYOK Client ID")
            return false
        }
        val url = buildAuthorizeUrl(context)
        _state.value = _state.value.copy(isAuthenticating = true, lastError = "")
        Log.i(TAG, "Starting Spotify PKCE OAuth login")
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.onFailure { e ->
            Log.e(TAG, "Failed to open Spotify OAuth browser", e)
            _state.value = _state.value.copy(
                isAuthenticating = false,
                lastError = "无法打开浏览器完成授权"
            )
        }.getOrDefault(false)
    }

    fun handleCallbackUri(context: Context, uri: Uri) {
        val appCtx = context.applicationContext
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            Log.w(TAG, "OAuth callback error=$error")
            _state.value = _state.value.copy(
                isAuthenticating = false,
                lastError = if (error == "access_denied") "已取消 Spotify 授权" else "授权失败：$error"
            )
            return
        }

        val code = uri.getQueryParameter("code")
        val returnedState = uri.getQueryParameter("state")
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expectedState = prefs.getString("pending_state", null)
        val verifier = prefs.getString("pending_verifier", null)

        if (code.isNullOrBlank() || verifier.isNullOrBlank()) {
            Log.w(TAG, "OAuth callback missing code or verifier")
            _state.value = _state.value.copy(
                isAuthenticating = false,
                lastError = "授权参数失效，请重新点击连接"
            )
            return
        }
        if (!expectedState.isNullOrBlank() && !returnedState.isNullOrBlank() && expectedState != returnedState) {
            Log.w(TAG, "OAuth state mismatch")
            _state.value = _state.value.copy(
                isAuthenticating = false,
                lastError = "授权状态校验失败，请重试"
            )
            return
        }

        _state.value = _state.value.copy(isAuthenticating = true, lastError = "")
        ioScope.launch {
            val ok = exchangeAuthorizationCode(appCtx, code, verifier)
            if (ok) {
                refreshPersonalLibrary(appCtx)
            }
        }
    }

    fun logout(context: Context) {
        playlistTracksCache.clear()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val preservedClientId = prefs.getString(KEY_CUSTOM_CLIENT_ID, null)?.trim().orEmpty()
        prefs.edit().clear().apply {
            if (preservedClientId.isNotBlank()) putString(KEY_CUSTOM_CLIENT_ID, preservedClientId)
        }.apply()
        _state.value = SpotifyAccountState(customClientId = preservedClientId)
    }

    fun importTokens(context: Context, accessToken: String, refreshToken: String, expiresInSec: Long = 3600L) {
        val appCtx = context.applicationContext
        if (accessToken.isBlank() && refreshToken.isBlank()) return
        val expiresAt = System.currentTimeMillis() + expiresInSec.coerceAtLeast(300L) * 1000L
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("access_token", accessToken)
            .apply {
                if (refreshToken.isNotBlank()) putString("refresh_token", refreshToken)
            }
            .putLong("expires_at", expiresAt)
            .apply()
        _state.value = _state.value.copy(
            isConnected = true,
            isAuthenticating = false,
            lastError = ""
        )
        Log.i(TAG, "Imported Spotify tokens directly, refreshing personal library...")
        ioScope.launch {
            refreshPersonalLibrary(appCtx)
        }
    }

    private suspend fun exchangeAuthorizationCode(
        appContext: Context,
        code: String,
        verifier: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val body = buildString {
            append("client_id=").append(enc(getActiveClientId(appContext)))
            append("&grant_type=authorization_code")
            append("&code=").append(enc(code))
            append("&redirect_uri=").append(enc(REDIRECT_URI))
            append("&code_verifier=").append(enc(verifier))
        }
        val resp = postForm("https://accounts.spotify.com/api/token", body)
        if (resp == null || resp.code !in 200..299) {
            Log.e(TAG, "Token exchange failed code=${resp?.code} body=${resp?.body?.take(240)}")
            _state.value = _state.value.copy(
                isAuthenticating = false,
                lastError = "换取 Spotify 令牌失败 (${resp?.code ?: "网络错误"})"
            )
            return@withContext false
        }
        val json = runCatching { JSONObject(resp.body) }.getOrNull() ?: return@withContext false
        val accessToken = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val expiresInSec = json.optLong("expires_in", 3600L)
        if (accessToken.isBlank()) {
            _state.value = _state.value.copy(isAuthenticating = false, lastError = "未收到有效令牌")
            return@withContext false
        }

        val expiresAt = System.currentTimeMillis() + expiresInSec * 1000L
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("access_token", accessToken)
            .apply {
                if (refreshToken.isNotBlank()) putString("refresh_token", refreshToken)
            }
            .putLong("expires_at", expiresAt)
            .remove("pending_verifier")
            .remove("pending_state")
            .apply()

        Log.i(TAG, "Spotify PKCE OAuth CONNECTED successfully!")
        _state.value = _state.value.copy(
            isConnected = true,
            isAuthenticating = false,
            lastError = ""
        )
        true
    }

    suspend fun getValidAccessToken(context: Context): String? = tokenMutex.withLock {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val access = prefs.getString("access_token", null)
        val refresh = prefs.getString("refresh_token", null)
        val expiresAt = prefs.getLong("expires_at", 0L)

        if (!access.isNullOrBlank() && System.currentTimeMillis() < expiresAt - 90_000L) {
            return@withLock access
        }
        if (refresh.isNullOrBlank()) {
            return@withLock access?.takeIf { System.currentTimeMillis() < expiresAt }
        }

        val body = buildString {
            append("client_id=").append(enc(getActiveClientId(appCtx)))
            append("&grant_type=refresh_token")
            append("&refresh_token=").append(enc(refresh))
        }
        val resp = withContext(Dispatchers.IO) {
            postForm("https://accounts.spotify.com/api/token", body)
        }
        if (resp != null && resp.code in 200..299) {
            val json = runCatching { JSONObject(resp.body) }.getOrNull()
            val newAccess = json?.optString("access_token").orEmpty()
            val newRefresh = json?.optString("refresh_token").orEmpty()
            val expiresIn = json?.optLong("expires_in", 3600L) ?: 3600L
            if (newAccess.isNotBlank()) {
                prefs.edit()
                    .putString("access_token", newAccess)
                    .apply { if (newRefresh.isNotBlank()) putString("refresh_token", newRefresh) }
                    .putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L)
                    .apply()
                Log.i(TAG, "Refreshed Spotify access token")
                return@withLock newAccess
            }
        } else if (resp?.code == 400 || resp?.code == 401) {
            Log.w(TAG, "Refresh token revoked (${resp.code}), disconnecting")
            logout(appCtx)
        }
        null
    }

    suspend fun refreshPersonalLibrary(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val token = getValidAccessToken(appCtx) ?: return@withContext
        _state.value = _state.value.copy(isLoadingLibrary = true, lastError = "")

        coroutineScope {
            val profileJob = async { fetchUserProfile(token) }
            val playlistsJob = async { fetchUserPlaylists(token) }
            val likedJob = async { fetchLikedSongs(token) }
            val recentJob = async { fetchRecentlyPlayed(token) }
            val topJob = async { fetchTopTracks(token) }

            val profile = profileJob.await()
            val playlists = playlistsJob.await()
            val likedPair = likedJob.await()
            val recent = recentJob.await()
            val top = topJob.await()

            if (profile != null) {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString("profile_id", profile.id)
                    .putString("profile_name", profile.displayName)
                    .putString("profile_avatar", profile.avatarUrl)
                    .putBoolean("profile_premium", profile.isPremium)
                    .apply()
            }

            _state.value = _state.value.copy(
                isConnected = true,
                isAuthenticating = false,
                isLoadingLibrary = false,
                profile = profile ?: _state.value.profile,
                userPlaylists = playlists.ifEmpty { _state.value.userPlaylists },
                likedSongs = likedPair.second.ifEmpty { _state.value.likedSongs },
                likedTotal = if (likedPair.first > 0) likedPair.first else _state.value.likedTotal,
                recentlyPlayed = recent.ifEmpty { _state.value.recentlyPlayed },
                topTracks = top.ifEmpty { _state.value.topTracks }
            )
            Log.i(
                TAG,
                "Personal library synced: user=${profile?.displayName} premium=${profile?.isPremium} " +
                    "playlists=${playlists.size} liked=${likedPair.first} recent=${recent.size} top=${top.size}"
            )
        }
    }

    suspend fun fetchPlaylistTracks(context: Context, playlistId: String, forceRefresh: Boolean = false): List<CatalogTrack> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) {
                playlistTracksCache[playlistId]?.let { return@withContext it }
            }
            val token = getValidAccessToken(context) ?: return@withContext emptyList()
            val page1 = fetchPlaylistTrackPage(token, playlistId, offset = 0, limit = 50)
            val result = mutableListOf<CatalogTrack>()
            result.addAll(page1.tracks)
            var nextOffset = page1.rawCount
            if (page1.total > nextOffset && page1.rawCount >= 50) {
                val page2 = fetchPlaylistTrackPage(token, playlistId, offset = nextOffset, limit = 50)
                nextOffset += page2.rawCount
                val seen = result.map { it.id }.toHashSet()
                page2.tracks.forEach { if (seen.add(it.id)) result.add(it) }
            }
            if (result.isNotEmpty()) {
                playlistTracksCache[playlistId] = result
                playlistNextOffsetCache[playlistId] = nextOffset
                playlistTotalCache[playlistId] = page1.total
            }
            result
        }

    suspend fun loadMorePlaylistTracks(context: Context, playlistId: String): List<CatalogTrack> =
        withContext(Dispatchers.IO) {
            val existing = playlistTracksCache[playlistId].orEmpty()
            val curOffset = playlistNextOffsetCache[playlistId] ?: existing.size
            val total = playlistTotalCache[playlistId] ?: Int.MAX_VALUE
            if (curOffset >= total) return@withContext existing
            val token = getValidAccessToken(context) ?: return@withContext existing
            val nextPage = fetchPlaylistTrackPage(token, playlistId, offset = curOffset, limit = 50)
            playlistNextOffsetCache[playlistId] = curOffset + nextPage.rawCount.coerceAtLeast(50)
            if (nextPage.tracks.isEmpty()) return@withContext existing
            val merged = LinkedHashMap<String, CatalogTrack>(existing.size + nextPage.tracks.size)
            existing.forEach { merged[it.id] = it }
            nextPage.tracks.forEach { merged.putIfAbsent(it.id, it) }
            val updated = merged.values.toList()
            playlistTracksCache[playlistId] = updated
            updated
        }

    suspend fun loadMoreLikedSongs(context: Context): Int = withContext(Dispatchers.IO) {
        val current = _state.value.likedSongs
        val total = _state.value.likedTotal
        if (total > 0 && current.size >= total) return@withContext 0
        val token = getValidAccessToken(context) ?: return@withContext 0
        val (_, extra) = fetchLikedSongsPage(token, offset = current.size, limit = 50)
        if (extra.isEmpty()) return@withContext 0
        val merged = LinkedHashMap<String, CatalogTrack>(current.size + extra.size)
        current.forEach { merged[it.id] = it }
        extra.forEach { merged.putIfAbsent(it.id, it) }
        val updated = merged.values.toList()
        _state.value = _state.value.copy(likedSongs = updated)
        updated.size - current.size
    }

    suspend fun checkTrackSaved(context: Context, spotifyTrackId: String): Boolean? = withContext(Dispatchers.IO) {
        val cleanId = spotifyTrackId.substringAfterLast(":").trim()
        if (cleanId.isBlank()) return@withContext null
        val trackUri = "spotify:track:$cleanId"
        val token = getValidAccessToken(context) ?: return@withContext null
        // Spotify 2026 Web API unified endpoint: GET /v1/me/library/contains?uris=...
        var resp = apiRequest("GET", "https://api.spotify.com/v1/me/library/contains?uris=${enc(trackUri)}", token)
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "checkTrackSaved /me/library/contains code=${resp?.code}, trying legacy /me/tracks/contains")
            resp = apiRequest("GET", "https://api.spotify.com/v1/me/tracks/contains?ids=${enc(cleanId)}", token)
        }
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "checkTrackSaved($cleanId) failed code=${resp?.code} body=${resp?.body?.take(120)}")
            return@withContext null
        }
        val saved = runCatching { JSONArray(resp.body).optBoolean(0) }.getOrNull()
        Log.i(TAG, "checkTrackSaved($cleanId) -> $saved")
        saved
    }

    suspend fun setTrackSaved(context: Context, spotifyTrackId: String, save: Boolean): Boolean = withContext(Dispatchers.IO) {
        val cleanId = spotifyTrackId.substringAfterLast(":").trim()
        if (cleanId.isBlank()) return@withContext false
        val trackUri = "spotify:track:$cleanId"
        val token = getValidAccessToken(context) ?: return@withContext false
        val method = if (save) "PUT" else "DELETE"
        // Spotify 2026 Web API unified endpoint: PUT/DELETE /v1/me/library?uris=...
        var resp = apiRequest(method, "https://api.spotify.com/v1/me/library?uris=${enc(trackUri)}", token, "")
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "setTrackSaved /me/library code=${resp?.code}, trying legacy /me/tracks")
            resp = apiRequest(method, "https://api.spotify.com/v1/me/tracks?ids=${enc(cleanId)}", token, "")
        }
        val ok = resp != null && resp.code in 200..299
        Log.i(TAG, "setTrackSaved($cleanId, save=$save) code=${resp?.code} ok=$ok")
        if (ok) {
            val curTotal = _state.value.likedTotal
            if (curTotal > 0) {
                _state.value = _state.value.copy(
                    likedTotal = (curTotal + if (save) 1 else -1).coerceAtLeast(0)
                )
            }
        }
        ok
    }

    private data class PlaylistTrackPage(val total: Int, val rawCount: Int, val tracks: List<CatalogTrack>)

    private fun fetchPlaylistTrackPage(token: String, playlistId: String, offset: Int, limit: Int): PlaylistTrackPage {
        // Spotify 2026 Web API uses /playlists/{id}/items (returns 403 on legacy /tracks)
        var resp = apiRequest("GET", "https://api.spotify.com/v1/playlists/$playlistId/items?limit=$limit&offset=$offset", token)
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "fetchPlaylistTracks($playlistId, offset=$offset) /items code=${resp?.code}, trying /tracks")
            resp = apiRequest("GET", "https://api.spotify.com/v1/playlists/$playlistId/tracks?limit=$limit&offset=$offset", token)
        }
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "fetchPlaylistTracks($playlistId, offset=$offset) failed code=${resp?.code}")
            return PlaylistTrackPage(0, 0, emptyList())
        }
        val list = mutableListOf<CatalogTrack>()
        var total = 0
        var rawCount = 0
        runCatching {
            val root = JSONObject(resp.body)
            total = root.optInt("total", 0)
            val items = root.optJSONArray("items") ?: JSONArray()
            rawCount = items.length()
            for (i in 0 until items.length()) {
                val wrap = items.optJSONObject(i) ?: continue
                val trackObj = wrap.optJSONObject("item") ?: wrap.optJSONObject("track") ?: continue
                parseSpotifyTrack(trackObj)?.let { list.add(it) }
            }
        }
        return PlaylistTrackPage(total, rawCount, list)
    }

    suspend fun searchTracks(context: Context, query: String): List<CatalogTrack> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isBlank()) return@withContext emptyList()
            val token = getValidAccessToken(context) ?: return@withContext emptyList()
            // Spotify 2026 Web API Development Mode caps search limit at 10 per request; fetch 2 pages in parallel
            coroutineScope {
                val p1 = async { fetchSearchPage(token, clean, offset = 0, limit = 10) }
                val p2 = async { fetchSearchPage(token, clean, offset = 10, limit = 10) }
                val merged = LinkedHashMap<String, CatalogTrack>()
                (p1.await() + p2.await()).forEach { merged.putIfAbsent(it.id, it) }
                merged.values.toList()
            }
        }

    private fun fetchSearchPage(token: String, clean: String, offset: Int, limit: Int): List<CatalogTrack> {
        val url = "https://api.spotify.com/v1/search?q=${enc(clean)}&type=track&limit=$limit&offset=$offset"
        val resp = apiRequest("GET", url, token) ?: return emptyList()
        if (resp.code !in 200..299) {
            Log.w(TAG, "Spotify search(offset=$offset) failed code=${resp.code} body=${resp.body.take(160)}")
            return emptyList()
        }
        val list = mutableListOf<CatalogTrack>()
        runCatching {
            val items = JSONObject(resp.body)
                .optJSONObject("tracks")
                ?.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                parseSpotifyTrack(items.optJSONObject(i) ?: continue)?.let { list.add(it) }
            }
        }
        return list
    }

    suspend fun playViaConnect(
        context: Context,
        trackUris: List<String> = emptyList(),
        contextUri: String? = null,
        offsetUri: String? = null,
    ): SpotifyConnectResult = withContext(Dispatchers.IO) {
        val token = getValidAccessToken(context) ?: return@withContext SpotifyConnectResult.Unauthenticated
        val deviceId = pickPreferredDeviceId(token) ?: return@withContext SpotifyConnectResult.NoActiveDevice

        val payload = JSONObject().apply {
            if (!contextUri.isNullOrBlank()) {
                put("context_uri", contextUri)
                if (!offsetUri.isNullOrBlank()) {
                    put("offset", JSONObject().put("uri", offsetUri))
                }
            } else if (trackUris.isNotEmpty()) {
                val arr = JSONArray()
                trackUris.take(25).forEach { arr.put(it) }
                put("uris", arr)
            }
        }

        val url = "https://api.spotify.com/v1/me/player/play?device_id=${enc(deviceId)}"
        val resp = apiRequest("PUT", url, token, payload.toString())
            ?: return@withContext SpotifyConnectResult.Error("网络连接失败")

        Log.i(TAG, "Spotify Connect PLAY device=$deviceId code=${resp.code}")
        when {
            resp.code in 200..299 -> SpotifyConnectResult.Success
            resp.code == 404 || resp.body.contains("NO_ACTIVE_DEVICE", ignoreCase = true) ->
                SpotifyConnectResult.NoActiveDevice
            resp.code == 403 && resp.body.contains("PREMIUM_REQUIRED", ignoreCase = true) ->
                SpotifyConnectResult.PremiumRequired
            resp.code == 401 -> SpotifyConnectResult.Unauthenticated
            else -> SpotifyConnectResult.Error("切歌失败 (${resp.code})")
        }
    }

    suspend fun addToQueueViaConnect(context: Context, trackUri: String): SpotifyConnectResult =
        withContext(Dispatchers.IO) {
            val token = getValidAccessToken(context) ?: return@withContext SpotifyConnectResult.Unauthenticated
            val deviceId = pickPreferredDeviceId(token) ?: return@withContext SpotifyConnectResult.NoActiveDevice
            val url = "https://api.spotify.com/v1/me/player/queue?uri=${enc(trackUri)}&device_id=${enc(deviceId)}"
            val resp = apiRequest("POST", url, token, "")
                ?: return@withContext SpotifyConnectResult.Error("网络连接失败")
            when {
                resp.code in 200..299 -> SpotifyConnectResult.Success
                resp.code == 404 || resp.body.contains("NO_ACTIVE_DEVICE", ignoreCase = true) ->
                    SpotifyConnectResult.NoActiveDevice
                resp.code == 403 && resp.body.contains("PREMIUM_REQUIRED", ignoreCase = true) ->
                    SpotifyConnectResult.PremiumRequired
                else -> SpotifyConnectResult.Error("加入队列失败 (${resp.code})")
            }
        }

    /**
     * Only target this headset's own Spotify client (or an active smartphone/headset session).
     * Never hijack an idle Mac/PC desktop speaker unexpectedly; return null so caller wakes local Spotify.
     */
    private fun pickPreferredDeviceId(token: String): String? {
        val resp = apiRequest("GET", "https://api.spotify.com/v1/me/player/devices", token)
        if (resp == null || resp.code !in 200..299) {
            Log.w(TAG, "Spotify devices HTTP failed code=${resp?.code} body=${resp?.body?.take(200)}")
            return null
        }
        val devices = runCatching {
            JSONObject(resp.body).optJSONArray("devices") ?: JSONArray()
        }.getOrNull() ?: return null

        var activeHeadsetId: String? = null
        var headsetId: String? = null

        val debugList = mutableListOf<String>()
        for (i in 0 until devices.length()) {
            val d = devices.optJSONObject(i) ?: continue
            val id = d.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = d.optString("name").lowercase()
            val type = d.optString("type").lowercase()
            val isActive = d.optBoolean("is_active", false)
            val isRestricted = d.optBoolean("is_restricted", false)
            debugList.add("$name($type,active=$isActive,rest=$isRestricted)")
            if (isRestricted) continue
            val isRemoteDesktopOrPhone = name.contains("macbook") || name.contains("imac") ||
                name.contains("iphone") || name.contains("ipad") ||
                name.contains("windows") || type == "computer" || type == "tv" || type == "speaker"
            val isHeadsetOrAndroid = !isRemoteDesktopOrPhone && (
                name.contains("pico") || name.contains("b3110") || name.contains("swan") ||
                    name.contains("android") || type == "smartphone" || type == "tablet" || type == "unknown"
                )
            if (isHeadsetOrAndroid) {
                if (isActive && activeHeadsetId == null) activeHeadsetId = id
                if (headsetId == null) headsetId = id
            }
        }
        Log.i(TAG, "Spotify devices: $debugList -> picked=${activeHeadsetId ?: headsetId}")
        return activeHeadsetId ?: headsetId
    }

    private fun fetchUserProfile(token: String): SpotifyUserProfile? {
        val resp = apiRequest("GET", "https://api.spotify.com/v1/me", token) ?: return null
        if (resp.code !in 200..299) return null
        return runCatching {
            val obj = JSONObject(resp.body)
            val imgs = obj.optJSONArray("images")
            val avatar = imgs?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            SpotifyUserProfile(
                id = obj.optString("id"),
                displayName = obj.optString("display_name").ifBlank { obj.optString("id", "Spotify 用户") },
                avatarUrl = avatar,
                isPremium = obj.optString("product").equals("premium", ignoreCase = true)
            )
        }.getOrNull()
    }

    private fun fetchUserPlaylists(token: String): List<SpotifyUserPlaylist> {
        val resp = apiRequest("GET", "https://api.spotify.com/v1/me/playlists?limit=40", token) ?: return emptyList()
        if (resp.code !in 200..299) {
            Log.w(TAG, "fetchUserPlaylists failed code=${resp.code} body=${resp.body.take(180)}")
            return emptyList()
        }
        val list = mutableListOf<SpotifyUserPlaylist>()
        runCatching {
            val items = JSONObject(resp.body).optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val imgs = obj.optJSONArray("images")
                val cover = imgs?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
                val total = obj.optJSONObject("items")?.optInt("total", 0)
                    ?: obj.optJSONObject("tracks")?.optInt("total", 0)
                    ?: 0
                val owner = obj.optJSONObject("owner")?.optString("display_name").orEmpty()
                list.add(
                    SpotifyUserPlaylist(
                        id = id,
                        name = name,
                        description = obj.optString("description"),
                        coverUrl = cover,
                        trackCount = total,
                        ownerName = owner,
                        uri = obj.optString("uri").ifBlank { "spotify:playlist:$id" }
                    )
                )
            }
        }.onFailure { Log.w(TAG, "parseUserPlaylists error", it) }
        return list
    }

    private fun fetchLikedSongs(token: String): Pair<Int, List<CatalogTrack>> {
        val (total, page1) = fetchLikedSongsPage(token, offset = 0, limit = 50)
        if (total <= page1.size || page1.size < 50) return total to page1
        val (_, page2) = fetchLikedSongsPage(token, offset = 50, limit = 50)
        val merged = LinkedHashMap<String, CatalogTrack>(page1.size + page2.size)
        page1.forEach { merged[it.id] = it }
        page2.forEach { merged.putIfAbsent(it.id, it) }
        return total to merged.values.toList()
    }

    private fun fetchLikedSongsPage(token: String, offset: Int, limit: Int): Pair<Int, List<CatalogTrack>> {
        val resp = apiRequest("GET", "https://api.spotify.com/v1/me/tracks?limit=$limit&offset=$offset", token)
            ?: return 0 to emptyList()
        if (resp.code !in 200..299) {
            Log.w(TAG, "fetchLikedSongs(offset=$offset) failed code=${resp.code} body=${resp.body.take(180)}")
            return 0 to emptyList()
        }
        var total = 0
        val list = mutableListOf<CatalogTrack>()
        runCatching {
            val root = JSONObject(resp.body)
            total = root.optInt("total", 0)
            val items = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val wrap = items.optJSONObject(i) ?: continue
                val trackObj = wrap.optJSONObject("track") ?: wrap.optJSONObject("item") ?: continue
                parseSpotifyTrack(trackObj)?.let { list.add(it) }
            }
        }.onFailure { Log.w(TAG, "parseLikedSongs error", it) }
        return total to list
    }

    private fun fetchRecentlyPlayed(token: String): List<CatalogTrack> {
        val resp = apiRequest("GET", "https://api.spotify.com/v1/me/player/recently-played?limit=24", token)
            ?: return emptyList()
        if (resp.code !in 200..299) return emptyList()
        val list = mutableListOf<CatalogTrack>()
        val seen = HashSet<String>()
        runCatching {
            val items = JSONObject(resp.body).optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                val parsed = parseSpotifyTrack(trackObj) ?: continue
                if (seen.add(parsed.id)) list.add(parsed)
            }
        }
        return list
    }

    private fun fetchTopTracks(token: String): List<CatalogTrack> {
        var resp = apiRequest("GET", "https://api.spotify.com/v1/me/top/tracks?limit=20&time_range=short_term", token)
        if (resp == null || resp.code !in 200..299) {
            resp = apiRequest("GET", "https://api.spotify.com/v1/me/top/tracks?limit=10", token)
        }
        if (resp == null || resp.code !in 200..299) return emptyList()
        val list = mutableListOf<CatalogTrack>()
        runCatching {
            val items = JSONObject(resp.body).optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                parseSpotifyTrack(items.optJSONObject(i) ?: continue)?.let { list.add(it) }
            }
        }
        if (list.size < 6) {
            val med = apiRequest("GET", "https://api.spotify.com/v1/me/top/tracks?limit=20&time_range=medium_term", token)
            if (med != null && med.code in 200..299) {
                val seen = list.map { it.id }.toHashSet()
                runCatching {
                    val items = JSONObject(med.body).optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        val parsed = parseSpotifyTrack(items.optJSONObject(i) ?: continue) ?: continue
                        if (seen.add(parsed.id)) list.add(parsed)
                    }
                }
            }
        }
        return list
    }

    private fun parseSpotifyTrack(obj: JSONObject): CatalogTrack? {
        val id = obj.optString("id")
        val title = obj.optString("name").trim()
        if (id.isBlank() || title.isBlank()) return null

        val artistsArr = obj.optJSONArray("artists")
        val artists = buildList {
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val n = artistsArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (n.isNotBlank()) add(n)
                }
            }
        }.joinToString(", ")

        val albumObj = obj.optJSONObject("album")
        val albumName = albumObj?.optString("name").orEmpty()
        val images = albumObj?.optJSONArray("images")
        val artUrl = when {
            images == null || images.length() == 0 -> ""
            images.length() >= 2 -> images.optJSONObject(0)?.optString("url")
                ?.takeIf { it.isNotBlank() }
                ?: images.optJSONObject(1)?.optString("url").orEmpty()
            else -> images.optJSONObject(0)?.optString("url").orEmpty()
        }

        val uri = obj.optString("uri").ifBlank { "spotify:track:$id" }
        val durationMs = obj.optLong("duration_ms", 0L)
        val preview = obj.optString("preview_url").takeIf { it.isNotBlank() && it != "null" }

        return CatalogTrack(
            id = "sp_$id",
            title = title,
            artist = artists.ifBlank { "Spotify" },
            album = albumName,
            durationMs = durationMs,
            artworkUrl = artUrl,
            previewUrl = preview,
            spotifyUri = uri,
            source = "Spotify"
        )
    }

    private data class HttpResp(val code: Int, val body: String)

    private fun apiRequest(method: String, urlStr: String, token: String, jsonBody: String? = null): HttpResp? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 9000
                readTimeout = 10000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
                if (jsonBody != null) {
                    doOutput = true
                    if (jsonBody.isNotEmpty()) {
                        setRequestProperty("Content-Type", "application/json")
                        outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
                    } else {
                        setRequestProperty("Content-Length", "0")
                        outputStream.use { }
                    }
                }
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                HttpResp(code, body)
            } finally {
                conn.disconnect()
            }
        }.onFailure { e ->
            Log.w(TAG, "apiRequest($method $urlStr) error: ${e.message}")
        }.getOrNull()
    }

    private fun postForm(urlStr: String, formBody: String): HttpResp? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 10000
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                HttpResp(code, body)
            } finally {
                conn.disconnect()
            }
        }.onFailure { e ->
            Log.w(TAG, "postForm error: ${e.message}")
        }.getOrNull()
    }

    private fun generateRandomUrlSafe(length: Int): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        val rng = SecureRandom()
        return buildString(length) {
            repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) }
        }
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
