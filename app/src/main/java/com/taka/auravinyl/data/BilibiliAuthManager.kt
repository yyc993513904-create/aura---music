package com.taka.auravinyl.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class BilibiliAccountState(
    val isConnected: Boolean = false,
    val uid: String = "",
    val uname: String = "",
    val avatarUrl: String? = null,
    val isVip: Boolean = false,
    val vipLabel: String = "",
    val qrStatus: String = "idle", // idle, loading, waiting_scan, scanned_confirm, expired, success, error
    val qrMessage: String = "",
    val qrBitmap: Bitmap? = null,
    val qrUrl: String = "",
)

object BilibiliAuthManager {
    private const val TAG = "AuraBiliAuth"
    private const val PREFS_NAME = "aura_bili_auth"
    private const val UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    private val _state = MutableStateFlow(BilibiliAccountState())
    val state: StateFlow<BilibiliAccountState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var cachedCookieHeader: String = ""

    @Volatile
    private var guestBuvid3: String = ""

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sessdata = prefs.getString("SESSDATA", null).orEmpty()
        val biliJct = prefs.getString("bili_jct", null).orEmpty()
        val dedeUid = prefs.getString("DedeUserID", null).orEmpty()
        val buvid3 = prefs.getString("buvid3", null).orEmpty()
        val uname = prefs.getString("uname", null).orEmpty()
        val avatar = prefs.getString("avatar", null)
        val isVip = prefs.getBoolean("is_vip", false)
        val vipLabel = prefs.getString("vip_label", null).orEmpty()

        if (sessdata.isNotBlank()) {
            cachedCookieHeader = assembleCookie(sessdata, biliJct, dedeUid, buvid3)
            _state.value = BilibiliAccountState(
                isConnected = true,
                uid = dedeUid,
                uname = uname.ifBlank { "B 站用户" },
                avatarUrl = avatar,
                isVip = isVip,
                vipLabel = vipLabel
            )
            ioScope.launch { refreshProfile(appCtx) }
        }
    }

    fun isLoggedIn(): Boolean = _state.value.isConnected && cachedCookieHeader.contains("SESSDATA=")

    fun getCookieHeaderBlocking(): String {
        if (cachedCookieHeader.contains("SESSDATA=")) {
            if (!cachedCookieHeader.contains("buvid3=") && guestBuvid3.isBlank()) {
                fetchGuestBuvid3()
            }
            return if (cachedCookieHeader.contains("buvid3=") || guestBuvid3.isBlank()) {
                cachedCookieHeader
            } else {
                "$cachedCookieHeader; $guestBuvid3"
            }
        }
        if (guestBuvid3.isBlank()) {
            fetchGuestBuvid3()
        }
        return guestBuvid3
    }

    fun startQrLogin(context: Context, onLoggedIn: () -> Unit = {}) {
        val appCtx = context.applicationContext
        cancelQrLogin()
        _state.value = _state.value.copy(
            qrStatus = "loading",
            qrMessage = "正在生成 B 站登录二维码...",
            qrBitmap = null,
            qrUrl = ""
        )
        pollJob = ioScope.launch {
            val gen = httpGetWithCookies("https://passport.bilibili.com/x/passport-login/web/qrcode/generate")
            if (gen == null) {
                _state.value = _state.value.copy(qrStatus = "error", qrMessage = "网络异常，无法获取二维码")
                return@launch
            }
            val parsed = runCatching { JSONObject(gen.body) }.getOrNull()
            val data = parsed?.optJSONObject("data")
            val qrUrl = data?.optString("url").orEmpty()
            val qrKey = data?.optString("qrcode_key").orEmpty()
            if (qrUrl.isBlank() || qrKey.isBlank()) {
                _state.value = _state.value.copy(qrStatus = "error", qrMessage = "生成二维码失败，请重试")
                return@launch
            }

            val bmp = renderQrBitmap(qrUrl, 440)
            Log.i(TAG, "BILI_QR_READY url=$qrUrl")
            _state.value = _state.value.copy(
                qrStatus = "waiting_scan",
                qrMessage = "请用手机哔哩哔哩 App 扫码登录（解锁 1080P+ / 4K 超清 MV）",
                qrBitmap = bmp,
                qrUrl = qrUrl
            )

            // Poll up to 90 times (~180 seconds)
            val pollUrl = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=${URLEncoder.encode(qrKey, "UTF-8")}"
            for (attempt in 0 until 90) {
                if (!isActive) return@launch
                delay(2000L)
                val poll = httpGetWithCookies(pollUrl) ?: continue
                val pJson = runCatching { JSONObject(poll.body) }.getOrNull() ?: continue
                val pData = pJson.optJSONObject("data") ?: continue
                val code = pData.optInt("code", -1)
                when (code) {
                    86101 -> {
                        // Still waiting for scan
                    }
                    86090 -> {
                        _state.value = _state.value.copy(
                            qrStatus = "scanned_confirm",
                            qrMessage = "已扫码！请在手机上点击「确认登录」"
                        )
                    }
                    86038 -> {
                        _state.value = _state.value.copy(
                            qrStatus = "expired",
                            qrMessage = "二维码已过期，点击刷新重新扫码"
                        )
                        return@launch
                    }
                    0 -> {
                        val redirectUrl = pData.optString("url")
                        val cookies = mutableMapOf<String, String>()
                        poll.cookies.forEach { (k, v) -> cookies[k] = v }
                        if (redirectUrl.isNotBlank()) {
                            runCatching {
                                val u = Uri.parse(redirectUrl)
                                listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5").forEach { key ->
                                    val v = u.getQueryParameter(key)
                                    if (!v.isNullOrBlank()) cookies[key] = v
                                }
                            }
                        }
                        val sess = cookies["SESSDATA"].orEmpty()
                        val jct = cookies["bili_jct"].orEmpty()
                        val uid = cookies["DedeUserID"].orEmpty()
                        if (sess.isBlank()) {
                            _state.value = _state.value.copy(qrStatus = "error", qrMessage = "未获取到登录凭证，请重试")
                            return@launch
                        }
                        fetchGuestBuvid3()
                        val buvid = guestBuvid3.substringAfter("buvid3=", "").substringBefore(";")
                        saveCookies(appCtx, sess, jct, uid, buvid)
                        refreshProfile(appCtx)
                        MusicCatalogRepository.clearVideoStreamCache()
                        _state.value = _state.value.copy(
                            qrStatus = "success",
                            qrMessage = "已成功关联 B 站账号，正在为你解锁最高画质！"
                        )
                        Log.i(TAG, "Bilibili QR login SUCCESS uid=$uid uname=${_state.value.uname} vip=${_state.value.isVip}")
                        onLoggedIn()
                        return@launch
                    }
                }
            }
            _state.value = _state.value.copy(qrStatus = "expired", qrMessage = "扫码超时，点击刷新重试")
        }
    }

    fun cancelQrLogin() {
        pollJob?.cancel()
        pollJob = null
        if (_state.value.qrStatus != "idle") {
            _state.value = _state.value.copy(qrStatus = "idle", qrMessage = "", qrBitmap = null, qrUrl = "")
        }
    }

    fun importCookie(context: Context, sessdata: String, biliJct: String = "", dedeUid: String = "") {
        if (sessdata.isBlank()) return
        val appCtx = context.applicationContext
        ioScope.launch {
            fetchGuestBuvid3()
            val buvid = guestBuvid3.substringAfter("buvid3=", "").substringBefore(";")
            saveCookies(appCtx, sessdata, biliJct, dedeUid, buvid)
            refreshProfile(appCtx)
            MusicCatalogRepository.clearVideoStreamCache()
        }
    }

    fun logout(context: Context) {
        cancelQrLogin()
        cachedCookieHeader = ""
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        MusicCatalogRepository.clearVideoStreamCache()
        _state.value = BilibiliAccountState()
    }

    private fun saveCookies(appCtx: Context, sessdata: String, biliJct: String, dedeUid: String, buvid3: String) {
        cachedCookieHeader = assembleCookie(sessdata, biliJct, dedeUid, buvid3)
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("SESSDATA", sessdata)
            .putString("bili_jct", biliJct)
            .putString("DedeUserID", dedeUid)
            .putString("buvid3", buvid3)
            .apply()
        _state.value = _state.value.copy(isConnected = true, uid = dedeUid)
    }

    suspend fun refreshProfile(context: Context) = withContext(Dispatchers.IO) {
        val cookie = getCookieHeaderBlocking()
        if (!cookie.contains("SESSDATA=")) return@withContext
        val resp = httpGetWithCookies(
            "https://api.bilibili.com/x/web-interface/nav",
            extraHeaders = mapOf("Cookie" to cookie, "Referer" to "https://www.bilibili.com/")
        ) ?: return@withContext
        runCatching {
            val root = JSONObject(resp.body)
            if (root.optInt("code") != 0) return@runCatching
            val data = root.optJSONObject("data") ?: return@runCatching
            if (!data.optBoolean("isLogin", false)) {
                Log.w(TAG, "Bilibili cookie expired (isLogin=false), clearing stale session")
                logout(context)
                return@runCatching
            }
            val uname = data.optString("uname").ifBlank { "B 站用户" }
            val face = data.optString("face").let { if (it.startsWith("http://")) it.replace("http://", "https://") else it }
            val uid = data.optLong("mid").takeIf { it > 0 }?.toString() ?: _state.value.uid
            val vipStatus = data.optInt("vipStatus", 0) == 1
            val labelText = data.optJSONObject("vip")?.optJSONObject("label")?.optString("text").orEmpty()
            val vipLabel = when {
                labelText.isNotBlank() -> labelText
                vipStatus -> "大会员 · 4K 超清"
                else -> "B 站已登录 · 1080P"
            }

            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("uname", uname)
                .putString("avatar", face)
                .putBoolean("is_vip", vipStatus)
                .putString("vip_label", vipLabel)
                .apply()

            _state.value = _state.value.copy(
                isConnected = true,
                uid = uid,
                uname = uname,
                avatarUrl = face.ifBlank { null },
                isVip = vipStatus,
                vipLabel = vipLabel
            )
            Log.i(TAG, "Bilibili profile synced: uname=$uname vip=$vipStatus label=$vipLabel")
        }
    }

    private fun assembleCookie(sessdata: String, biliJct: String, dedeUid: String, buvid3: String): String {
        return buildList {
            if (sessdata.isNotBlank()) add("SESSDATA=$sessdata")
            if (biliJct.isNotBlank()) add("bili_jct=$biliJct")
            if (dedeUid.isNotBlank()) add("DedeUserID=$dedeUid")
            if (buvid3.isNotBlank()) add("buvid3=$buvid3")
        }.joinToString("; ")
    }

    private fun fetchGuestBuvid3() {
        runCatching {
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
                if (joined.isNotBlank()) guestBuvid3 = joined
            } finally {
                conn.disconnect()
            }
        }
    }

    private data class HttpWithCookies(val code: Int, val body: String, val cookies: Map<String, String>)

    private fun httpGetWithCookies(urlStr: String, extraHeaders: Map<String, String> = emptyMap()): HttpWithCookies? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 9000
                setRequestProperty("User-Agent", UA)
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val cookieMap = mutableMapOf<String, String>()
                conn.headerFields["Set-Cookie"]?.forEach { line ->
                    val kv = line.substringBefore(";").trim()
                    val eq = kv.indexOf('=')
                    if (eq > 0) {
                        cookieMap[kv.substring(0, eq).trim()] = kv.substring(eq + 1).trim()
                    }
                }
                HttpWithCookies(code, body, cookieMap)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun renderQrBitmap(content: String, sizePx: Int): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val rowOff = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[rowOff + x] = if (matrix.get(x, y)) AndroidColor.parseColor("#0B1020") else AndroidColor.WHITE
                }
            }
            Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }
}
