package com.taka.auravinyl.content;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.Visualizer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

/** One opted-in route, either the app's own player or verified Spotify. Registration, Visualizer and DSP run on a private looper.
 * Only the 48-float copy and state transitions take the renderer's lock. */
final class AuraSessionSpectrum {
    private static final String PLAYER = "com.spotify.music";
    private static final String TAG = "AuraLiveFFT";
    private static final String PERMISSION = "\u8BF7\u5141\u8BB8\u97F3\u9891\u6743\u9650\uFF0C\u4EE5\u8BFB\u53D6 Spotify \u9891\u8C31";
    private static final String WAITING = "\u8BF7\u5728\u672C\u673A Spotify \u64AD\u653E\uFF0C\u82E5\u5DF2\u64AD\u653E\u8BF7\u6682\u505C\u518D\u7EE7\u7EED";
    private static final String SILENT = "\u672A\u6536\u5230\u9891\u8C31\uFF0C\u8BF7\u68C0\u67E5\u672C\u673A Spotify \u64AD\u653E";
    private final Context context;
    private final LiveInputFrame frame = new LiveInputFrame();
    private volatile Route active;
    private String message = "\u7B49\u5F85\u97F3\u9891\u6388\u6743";
    private int generation;

    AuraSessionSpectrum(Context context) { this.context = context; }

    synchronized String status() {
        if (active == null || !frame.fresh(SystemClock.elapsedRealtime())) return message;
        return active.owned ? "本地播放 · 实时频谱" : "Spotify · 实时频谱";
    }
    // Silence can be an intentional rest. A syntactically valid callback
    // is a liveness hint only. It can never supply an onset or arm a room.
    boolean receiving(long now) {
        Route r = active;
        if (r == null) return false;
        long packet = r.lastPacket;
        return packet > 0 && now - packet < 650L && active == r;
    }
    synchronized int epoch() { return generation; }

    synchronized boolean read(float[] dst) {
        return frame.read(dst, SystemClock.elapsedRealtime());
    }

    // start/stop are called by the UI owner, never on a transient loss of focus.
    // Only the no-argument entry point may register for verified Spotify broadcasts.
    void start() { begin(null); }

    // Pass the player's actual session ID. Zero/unset IDs must never select the global mix.
    void startOwned(int id) { begin(id); }

    private synchronized void begin(Integer localId) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stop();
            message = localId == null ? PERMISSION : "请允许音频权限，以读取本地播放频谱";
            return;
        }
        if (localId != null && localId <= 0) {
            stop();
            message = "等待本地音乐开始播放";
            return;
        }
        if (active != null) {
            if (java.util.Objects.equals(active.localId, localId)) return;
            stop();
        }
        Route next = new Route(localId);
        active = next;
        message = next.owned ? "正在连接本地播放" : "正在连接 Spotify";
        if (next.owned) next.handler.post(() -> next.attach(localId));
        else next.handler.post(next::register);
    }

    // Some players reuse one session across a gapless track transition.
    // Retire the last visible frame immediately, then let the callback
    // thread reset its own DSP. Never detach or restart a bound Visualizer.
    synchronized void nextTrack() {
        if (active == null) return;
        frame.clear();
        active.boundary++;
    }

    synchronized void stop() {
        Route previous = active;
        active = null;
        frame.clear();
        message = "频谱已关闭";
        // Invalidate synchronously. Native teardown may block, so keep it off the render thread.
        if (previous != null) previous.handler.post(previous::close);
    }

    private synchronized void changed(Route source, String msg, boolean opened) {
        if (active != source) return;
        frame.clear();
        if (opened) generation++;
        message = msg;
    }

    // Android can hide the sender UID. When installed Spotify owns a signature-only
    // permission, use it as a sender check in the system dispatcher. Aura requests none.
    private static String senderPermission(PackageManager pm, PackageInfo player) {
        if (player.permissions == null) return null;
        String fallback = null;
        for (PermissionInfo p : player.permissions) {
            if (PLAYER.equals(p.packageName) && p.name != null && p.name.startsWith(PLAYER + ".")
                    && p.protectionLevel == PermissionInfo.PROTECTION_SIGNATURE
                    && pm.checkPermission(p.name, PLAYER) == PackageManager.PERMISSION_GRANTED) {
                if (p.name.equals(PLAYER + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")) return p.name;
                fallback = p.name;
            }
        }
        return fallback;
    }

    private final class Route extends BroadcastReceiver implements Visualizer.OnDataCaptureListener {
        final Handler handler;
        private final AuraSessionDsp dsp = new AuraSessionDsp();
        private final float[] work = new float[52];
        private int uid, session, rate;
        private volatile int boundary;
        private int heardBoundary;
        private long lastData = -1, lastReport;
        private volatile long lastPacket = -1;
        private int packets, valid;
        private boolean registered, verifiedBySystem, enabled, hasData;
        private Visualizer effect;

        private final Integer localId;
        private final boolean owned;
        private final String silent;
        private boolean retryBusy = true;

        Route(Integer localId) {
            this.localId = localId;
            owned = localId != null;
            silent = owned ? "未收到本地播放频谱，请检查播放状态" : SILENT;
            HandlerThread thread = new HandlerThread(TAG);
            thread.start();
            handler = new Handler(thread.getLooper());
        }

        void register() {
            if (owned || active != this) return;
            try {
                PackageManager pm = context.getPackageManager();
                PackageInfo player = pm.getPackageInfo(PLAYER, PackageManager.GET_PERMISSIONS);
                if (player.applicationInfo == null || player.applicationInfo.uid <= 0) {
                    failed("\u65E0\u6CD5\u6838\u9A8C Spotify \u5B89\u88C5\u4FE1\u606F");
                    return;
                }
                uid = player.applicationInfo.uid;
                String sender = senderPermission(pm, player);
                verifiedBySystem = sender != null;
                IntentFilter filter = new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
                filter.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
                context.registerReceiver(this, filter, sender, handler, Context.RECEIVER_EXPORTED);
                registered = true;
                changed(this, WAITING, false);
                Log.i(TAG, verifiedBySystem ? "waiting sender=signature" : "waiting sender=identity");
            } catch (PackageManager.NameNotFoundException e) {
                failed("\u8BF7\u5148\u5728\u5934\u663E\u5B89\u88C5 Spotify");
            } catch (RuntimeException e) {
                failed("\u65E0\u6CD5\u76D1\u542C Spotify \u64AD\u653E\uFF0C\u8BF7\u91CD\u65B0\u8FDE\u63A5");
            }
        }

        private void failed(String reason) {
            synchronized (AuraSessionSpectrum.this) {
                if (active != this) return;
                active = null;
                frame.clear();
                message = reason;
            }
            close();
        }

        void close() {
            if (registered) {
                registered = false;
                try { context.unregisterReceiver(this); } catch (RuntimeException ignored) {}
            }
            detach();
            handler.getLooper().quitSafely();
        }

        @Override public void onReceive(Context ignored, Intent intent) {
            if (!registered || active != this || intent == null) return;
            try {
                boolean open = AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(intent.getAction());
                if (!open && !AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION.equals(intent.getAction())) return;
                if (!PLAYER.equals(intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))) return;
                int id = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
                if (id <= 0) return;
                int from = getSentFromUid();
                String pkg = getSentFromPackage();
                if ((from >= 0 && from != uid) || (pkg != null && !PLAYER.equals(pkg))) return;
                if (!verifiedBySystem && from < 0 && pkg == null) {
                    if (effect == null) changed(this, "\u65E0\u6CD5\u6838\u9A8C Spotify \u7684\u9891\u8C31\u6765\u6E90", false);
                    Log.w(TAG, "ignored unknown sender");
                    return;
                }
                if (!open) {
                    if (id == session) {
                        changed(this, WAITING, false);
                        detach();
                        Log.i(TAG, "session closed");
                    }
                    return;
                }
                if (id == session && effect != null && lastData >= 0 &&
                        SystemClock.elapsedRealtime() - lastData < LiveInputFrame.STALE_MS) return;
                changed(this, silent, false);
                detach();
                if (active == this) attach(id);
            } catch (RuntimeException e) {
                Log.w(TAG, "invalid session broadcast");
            }
        }

        private void attach(int id) {
            if (id <= 0 || active != this || (owned && localId != id)) return;
            try {
                effect = new Visualizer(id);
                if (effect.getEnabled()) {
                    detach();
                    // A just-closed previous route may still be releasing this session.
                    // Never change settings on a Visualizer already owned by someone else.
                    if (owned && retryBusy) {
                        retryBusy = false;
                        handler.postDelayed(() -> attach(id), 150L);
                    } else {
                        changed(this, owned ? "本地播放频谱正在被占用" : "Spotify 频谱正在被占用", false);
                    }
                    return;
                }
                check(effect.setCaptureSize(1024));
                int milliHz = Math.min(20000, Visualizer.getMaxCaptureRate());
                if (milliHz <= 0) throw new IllegalStateException();
                rate = effect.getSamplingRate() / 1000;
                check(effect.setDataCaptureListener(this, milliHz, false, true));
                check(effect.setEnabled(true));
                enabled = true;
                session = id;
                // Ignore duplicate OPEN before the first FFT, but retry a dead session after timeout.
                lastData = SystemClock.elapsedRealtime();
                changed(this, silent, true);
                Log.i(TAG, "attached fft=1024 rateMilliHz=" + milliHz);
            } catch (RuntimeException | LinkageError e) {
                detach();
                String reason = e instanceof SecurityException
                        ? (owned ? "请允许音频权限，以读取本地播放频谱" : PERMISSION)
                        : (owned ? "无法读取本地播放频谱，请重新连接" : "无法读取 Spotify 频谱，请暂停再播放");
                changed(this, reason, false);
                Log.w(TAG, "attach failed " + e.getClass().getSimpleName());
            }
        }

        private void detach() {
            Visualizer old = effect;
            effect = null;
            if (old != null) {
                if (enabled) {
                    try { old.setEnabled(false); } catch (RuntimeException | LinkageError ignored) {}
                    try { old.setDataCaptureListener(null, 0, false, false); } catch (RuntimeException | LinkageError ignored) {}
                }
                try { old.release(); } catch (RuntimeException | LinkageError ignored) {}
            }
            enabled = hasData = false;
            session = rate = packets = valid = 0;
            lastData = -1;
            lastPacket = -1;
            lastReport = SystemClock.elapsedRealtime();
            dsp.reset();
            java.util.Arrays.fill(work, 0f);
        }

        @Override public void onWaveFormDataCapture(Visualizer v, byte[] data, int mhz) {}

        @Override public void onFftDataCapture(Visualizer v, byte[] fft, int mhz) {
            if (active != this || !enabled || v == null || v != effect) return;
            final int ticket = boundary;
            if (heardBoundary != ticket) {
                dsp.reset();
                heardBoundary = ticket;
                hasData = false;
                lastData = -1;
            }
            long now = SystemClock.elapsedRealtime();
            int hz = mhz > 0 ? mhz / 1000 : rate;
            int peak = 0;
            if (fft != null && fft.length == 1024 && hz >= 8000 && hz <= 192000) {
                lastPacket = now;
                // Skip DC and Nyquist, as in 6.0. Do not retain the callback buffer.
                for (int j = 2; j < fft.length && peak < 4; j++)
                    peak = Math.max(peak, Math.abs((int) fft[j]));
            }
            packets++;
            if (peak < 4) {
                // Consume valid rests, but never publish them as notes.
                // Invalid data or a stale session must invalidate all memory.
                if (lastData >= 0 && now - lastData >= LiveInputFrame.STALE_MS) dsp.reset();
                dsp.push(fft,hz,now,work);
                if (hasData) {
                    changed(this, silent, false);
                    hasData = false;
                }
            } else {
                if (lastData >= 0 && now - lastData >= LiveInputFrame.STALE_MS) dsp.reset();
                dsp.push(fft, hz, now, work);
                synchronized (AuraSessionSpectrum.this) {
                    if (active != this || ticket != boundary) return;
                    frame.publish(work, now);
                }
                hasData = true;
                valid++;
            }
            lastData = now;
            if (now - lastReport >= 2000) {
                Log.i(TAG, "callbacks=" + packets + " nonzero=" + valid);
                lastReport = now;
                packets = valid = 0;
            }
        }
    }

    private static void check(int status) {
        if (status != Visualizer.SUCCESS) throw new IllegalStateException();
    }
}
