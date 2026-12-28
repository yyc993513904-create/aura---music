package com.taka.auravinyl.content

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.*
import com.taka.auravinyl.media.MediaBridge
import com.taka.auravinyl.media.SpatialAudioEngine
import kotlinx.coroutines.*

/** One explicit tap owns the handoff. No work is scheduled during normal listening. */
internal class SeasonLaunch(
    private val context: Context, private val tide: TideSession,
    private val bridge: MediaBridge, private val direct: SpatialAudioEngine,
    private val scope: CoroutineScope
) {
    private val preferences = context.getSharedPreferences("aura_listening", Context.MODE_PRIVATE)
    var last by mutableStateOf(preferences.getString("last_music_app", "").orEmpty())
        private set
    var hint by mutableStateOf("")
        private set
    var pending by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var owned: Long? = null
    private var serial = 0L

    fun played(pkg: String) {
        if (LongSeason.eligible(pkg) && last != pkg) {
            last = pkg
            preferences.edit().putString("last_music_app", pkg).apply()
        }
    }

    fun choice(active: String) = LongSeason.source(last, active, bridge::isPackageInstalled)

    private fun clearConnection() {
        if (owned == tide.connectionGeneration && !tide.closed && !tide.target && !tide.visible) tide.disarm()
        owned = null
    }

    fun cancel() {
        ++serial
        job?.cancel()
        job = null
        clearConnection()
        pending = false
        hint = ""
    }

    fun start() {
        if (pending || tide.closed || tide.target || tide.visible || tide.motionPrompt || tide.requesting) return
        bridge.refreshSessions()
        val pkg = choice(bridge.state.value.packageName)
        if (pkg == null) {
            hint = "请先在头显安装 Spotify 或网易云音乐"
            return
        }
        val round = ++serial
        pending = true
        hint = "正在连接" + LongSeason.label(pkg)
        job = scope.launch {
            try {
                play(pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hint = "连接中断，请在播放器开启曲目后再试"
            } finally {
                if (serial == round) {
                    clearConnection()
                    pending = false
                }
            }
        }
    }

    private fun validWindow() = !tide.closed && !tide.visible && !tide.target
    private fun sameSource(pkg: String) = tide.ownedId == null && !tide.unsupported &&
        tide.externalPackage == pkg && bridge.state.value.packageName == pkg && !direct.state.value.isActive

    private fun openSong(pkg: String): Boolean {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse(LongSeason.link(pkg))).setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(link) }.isSuccess
    }

    private fun returnToPlayer() {
        val back = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { context.startActivity(back) }
    }

    private suspend fun play(pkg: String) {
        val name = LongSeason.label(pkg)
        fun now() = SystemClock.elapsedRealtime()
        if (!bridge.state.value.hasListenerPermission) {
            hint = "请允许「星弦 · Aura」同步封面与播控"
            if (!bridge.openNotificationListenerSettings()) return
            val until = now() + 60_000
            while (!bridge.state.value.hasListenerPermission && validWindow() && now() < until) {
                delay(450)
                bridge.refreshSessions()
            }
            if (!bridge.state.value.hasListenerPermission || now() >= until || !validWindow()) return
        }
        bridge.selectSource(pkg)
        if (direct.state.value.isActive) direct.deactivate()
        bridge.refreshSessions()
        val bound = withTimeoutOrNull(2500) {
            while (!sameSource(pkg) && validWindow()) delay(40)
            sameSource(pkg)
        }
        if (bound != true || !validWindow()) {
            hint = "没有连上$name，请重新选择音乐来源"
            return
        }
        if (!tide.armed) {
            hint = if (tide.cloud) "请允许网易云音乐播放共享" else "请允许读取播放频谱"
            tide.enable()
            owned = tide.connectionGeneration
            val limit = now() + 60_000
            while (tide.requesting && validWindow() && now() < limit) delay(100)
            if (tide.requesting || now() >= limit) { hint = "授权超时，请重试"; return }
        }
        if (!validWindow() || !sameSource(pkg) || !tide.armed) {
            hint = if (tide.permissionDenied) "请在系统设置中允许星弦访问音频" else tide.status
            return
        }

        val generation = tide.connectionGeneration
        val gate = LongSeason.Confirmation()
        val start = now()
        var refreshed = start
        var opened = false
        var returned = false
        var verified = false
        var resumed = false
        var requested = false
        var coldRequest = false
        var sentAt = start
        fun send(resume: Boolean) = bridge.requestRecording(pkg, LongSeason.link(pkg),
            if (pkg == NETEASE) LongSeason.neteaseId else LongSeason.link(pkg), resume)

        while (validWindow() && now() - start < 45_000L) {
            currentCoroutineContext().ensureActive()
            if (!sameSource(pkg) || generation != tide.connectionGeneration || !tide.armed) {
                hint = "音乐来源已更改或断开"
                return
            }
            if (now() - refreshed >= 1200) {
                bridge.refreshSessions()
                refreshed = now()
            }
            val track = bridge.state.value
            if (!track.hasListenerPermission) { hint = "需要同步封面与播控才能核对版本"; return }
            val local = bridge.localSession(pkg)
            if (track.hasActiveSession && !local) {
                hint = "请先把$name 的播放设备切回这台 PICO"
                return
            }
            val match = LongSeason.matches(pkg, track) && local
            val playing = match && track.isPlaying
            if (verified && !playing) {
                hint = "已暂停或切歌，自动进入已取消"
                return
            }
            if (playing) {
                if (!verified) {
                    verified = true
                    // Only an observed matching playback can request focus back.
                    if (opened && !returned && bridge.refreshInteractiveState()) {
                        returned = true
                        returnToPlayer()
                    }
                }
                hint = if (tide.canEnter) "已确认录音室版 · 正在进入星云" else "已确认录音室版 · 等待音乐信号"
                if (gate.ready(now(), tide.canEnter, tide.pos)) {
                    bridge.refreshSessions()
                    val current = bridge.state.value
                    if (validWindow() && sameSource(pkg) && generation == tide.connectionGeneration &&
                        tide.canEnter && tide.mesh == null && !tide.motionPrompt && !tide.requesting &&
                        bridge.refreshInteractiveState() && bridge.localSession(pkg) && current.isPlaying &&
                        LongSeason.matches(pkg, current) && now() - start < 45_000L) {
                        tide.request?.invoke()
                        if (tide.target) {
                            owned = null
                            played(pkg)
                            hint = ""
                            return
                        }
                    }
                    hint = "播放状态已变化，请再试一次"
                    return
                }
            } else {
                if (match) coldRequest = false
                if (match && !resumed) {
                    resumed = true
                    requested = send(true)
                    sentAt = now()
                } else if (!match && !requested && !opened) {
                    requested = send(false)
                    sentAt = now()
                }
                if (coldRequest && local && !match && now() - sentAt in 1200L..5500L) {
                    // The page can create the first controllable session without starting the song.
                    coldRequest = false
                    requested = send(false)
                }
                if (!opened && (!requested || now() - sentAt >= 2400)) {
                    coldRequest = !local && !requested
                    opened = openSong(pkg)
                    if (!opened) {
                        hint = "请在$name 播放 Fishmans 的 1996 录音室版"
                        return
                    }
                }
                hint = when {
                    !opened -> "正在请$name 播放录音室版"
                    track.isPlaying && track.title.contains("long season", true) ->
                        "版本未确认 · 请选择 1996 年约 35 分钟的完整版"
                    else -> "若未播放，请在$name 点播放，再回到星弦"
                }
            }
            delay(100)
        }
        hint = if (verified) "尚无音乐信号，请暂停再播放后重试" else "未确认录音室版，请检查登录和播放权限"
    }
}
