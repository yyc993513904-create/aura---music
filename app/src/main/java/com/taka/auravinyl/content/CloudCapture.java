package com.taka.auravinyl.content;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import java.util.Arrays;

/** Single owner. A projection is never reused, persisted or resumed after process death. */
final class CloudCapture {
    static final String NETEASE = "com.netease.cloudmusic";
    static final String QISHUI = "com.luna.music";
    static boolean supports(String pkg) {
        return NETEASE.equals(pkg) || QISHUI.equals(pkg);
    }
    static String label(String pkg) {
        if (QISHUI.equals(pkg)) return "汽水音乐";
        if (NETEASE.equals(pkg)) return "网易云音乐";
        throw new IllegalArgumentException("Unknown playback source");
    }
    private static volatile Session current;
    private static int generation;
    private static String message = "请允许播放器共享音频";
    private CloudCapture() {}

    static final class Session {
        final int id;
        final String player, name, audibleStatus, quietStatus;
        final int uid;
        final CloudDsp dsp;
        volatile int boundary;
        volatile boolean connected;
        Session(int token, String pkg, int playerUid) {
            id = token;
            player = pkg;
            uid = playerUid;
            name = label(pkg);
            audibleStatus = name + " · 系统音频";
            quietStatus = "未收到声音，请在" + name + "播放可共享的歌曲";
            dsp = NETEASE.equals(pkg) ? CloudDsp.netEase() : new CloudDsp();
        }
    }

    static synchronized boolean start(Context context, String player, int result, Intent grant) {
        if (current != null || !supports(player)) return false;
        String name = label(player);
        if (result != Activity.RESULT_OK || grant == null) {
            message = "未允许系统共享，请重新授权";
            return false;
        }
        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            message = "请允许音频权限，再开启" + name + "共享";
            return false;
        }
        try {
            int uid = context.getPackageManager().getApplicationInfo(player, 0).uid;
            if (uid <= 0 || uid == android.os.Process.myUid()) throw new SecurityException();
            current = new Session(++generation, player, uid);
            message = "正在连接" + name;
            Intent request = new Intent(context, CloudService.class)
                .putExtra("owner", current.id).putExtra("grant", grant);
            if (context.startForegroundService(request) == null) throw new IllegalStateException();
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            message = "请先安装" + name;
        } catch (RuntimeException | LinkageError failed) {
            message = "未能开启" + name + "共享，请重新授权";
        }
        current = null;
        return false;
    }

    static synchronized void stop(Context context) {
        if (current == null) return;
        ended(current, current.name + "共享已停止");
        try { context.stopService(new Intent(context, CloudService.class)); }
        catch (RuntimeException ignored) { /* The reader also checks ownership on every packet. */ }
    }
    static synchronized boolean running() { return current != null; }
    static synchronized int epoch() { return generation; }
    static synchronized String status() {
        if (current == null || !current.connected) return message;
        return current.dsp.audible(SystemClock.elapsedRealtime()) ?
            current.audibleStatus : current.quietStatus;
    }
    static synchronized void nextTrack() {
        if (current == null) return;
        current.boundary++;
        current.dsp.reset();
    }
    static synchronized boolean read(float[] dst,float[] five) {
        Arrays.fill(five,0f);
        if (current != null && current.dsp.read(dst, SystemClock.elapsedRealtime(),five)) return true;
        Arrays.fill(dst, 0f);
        return false;
    }
    static synchronized boolean receiving(long now) {
        return current != null && current.dsp.receiving(now);
    }
    static synchronized Session owner(int id) {
        return current != null && id == current.id ? current : null;
    }
    static synchronized void ended(Session s, String why) {
        if (s == null || current != s) return;
        current = null;
        s.dsp.reset();
        message = why;
    }
    static synchronized int boundary(Session s) { return current == s ? s.boundary : -1; }
    // Serialize capture writes and boundary resets on the DSP. Never hold
    // the UI/session monitor across a transform. No DSP -> class lock path.
    static void accept(Session s, int ticket, short[] block, int count) {
        if (s == null) return;
        synchronized (s.dsp) {
            if (current != s || ticket != s.boundary) return;
            s.dsp.accept(block, count, SystemClock.elapsedRealtime());
            s.connected = true;
        }
    }
}
