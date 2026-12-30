package com.taka.auravinyl.content;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.Arrays;

/** Playback capture scoped exclusively to the selected player's validated UID. */
public final class CloudService extends Service {
    private static final String CHANNEL = "aura.cloud.playback", STOP = "com.taka.auravinyl.STOP_CLOUD";
    private static final int NOTIFICATION = 7315;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Capture capture;

    @Override public IBinder onBind(Intent i) { return null; }

    private void foreground(CloudCapture.Session session) {
        int owner = session.id;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "音乐播放共享", NotificationManager.IMPORTANCE_LOW);
        channel.setSound(null, null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        Intent cancel = new Intent(this, CloudService.class).setAction(STOP).putExtra("owner", owner);
        PendingIntent action = PendingIntent.getService(this, owner, cancel, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification info = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(com.taka.auravinyl.R.string.sharing_track, getString(com.taka.auravinyl.R.string.app_name), session.name))
            .setContentText("正在分析共享的播放声音，不使用麦克风")
            .setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, android.R.drawable.ic_media_pause), "停止共享", action).build())
            .build();
        startForeground(NOTIFICATION, info, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        int token = i == null ? -1 : i.getIntExtra("owner", -1);
        CloudCapture.Session session = CloudCapture.owner(token);
        if (session == null) {
            if (!CloudCapture.running()) stopSelfResult(id);
            return START_NOT_STICKY;
        }
        if (STOP.equals(i.getAction())) {
            finish(session, session.name + "共享已停止");
            return START_NOT_STICKY;
        }
        if (capture != null && capture.session == session) return START_NOT_STICKY;
        if (capture != null) release();
        try {
            foreground(session);
            Intent grant = i.getParcelableExtra("grant", Intent.class);
            if (grant == null) throw new SecurityException();
            int uid = getPackageManager().getApplicationInfo(session.player, 0).uid;
            if (uid != session.uid || uid <= 0 || uid == android.os.Process.myUid()) throw new SecurityException();
            MediaProjection projection = getSystemService(MediaProjectionManager.class)
                .getMediaProjection(Activity.RESULT_OK, grant);
            if (projection == null) throw new SecurityException();
            capture = new Capture(session, projection);
            projection.registerCallback(capture, main);
            Capture active = capture;
            new Thread(() -> active.pump(uid), "AuraCloudPlayback").start();
        } catch (Exception | LinkageError failed) { finish(session, "未能读取" + session.name + "，请重新授权"); }
        return START_NOT_STICKY;
    }

    private final class Capture extends MediaProjection.Callback {
        final CloudCapture.Session session;
        final MediaProjection projection;
        private AudioRecord recorder;
        private boolean closed;
        Capture(CloudCapture.Session owner, MediaProjection grant) {
            session = owner;
            projection = grant;
        }
        @Override public void onStop() { finish(session, session.name + "共享已停止"); }

        synchronized boolean begin(AudioRecord in) {
            if (closed || CloudCapture.owner(session.id) != session) return false;
            recorder = in;
            in.startRecording();
            if (in.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING ||
                in.getSampleRate() != 48000 || in.getChannelCount() != 2 ||
                in.getAudioFormat() != AudioFormat.ENCODING_PCM_16BIT) throw new IllegalStateException();
            return true;
        }

        void pump(int uid) {
            AudioRecord in = null;
            short[] block = new short[512 * 2];
            try {
                if (CloudCapture.NETEASE.equals(session.player)) {
                    try(java.io.InputStream m=getAssets().open("voices/five.bin")){
                        session.dsp.attach(m);
                    } catch(java.io.IOException e) { throw new IllegalStateException(e); }
                }
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
                final int min = AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
                if (min <= 0) throw new IllegalStateException();
                AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUid(uid).build();
                AudioFormat fmt = new AudioFormat.Builder().setSampleRate(48000)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
                in = new AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(min)
                    .setAudioPlaybackCaptureConfig(cfg).build();
                if (!begin(in)) return;
                for (;;) {
                    int ticket = CloudCapture.boundary(session);
                    if (ticket < 0) break;
                    int n = in.read(block, 0, block.length, AudioRecord.READ_BLOCKING);
                    if (n <= 0) break;
                    CloudCapture.accept(session, ticket, block, n);
                }
            } catch (RuntimeException | LinkageError ignored) {
                // Never retry behind the user's back or fall back to an input device.
            } finally {
                Arrays.fill(block, (short)0);
                synchronized (this) { recorder = null; }
                if (in != null) {
                    try { in.stop(); } catch (RuntimeException ignored) {}
                    try { in.release(); } catch (RuntimeException ignored) {}
                }
                main.post(() -> finish(session, "未能读取" + session.name + "，请重新授权"));
            }
        }
        synchronized void close() {
            if (closed) return;
            closed = true;
            if (recorder != null) try { recorder.stop(); } catch (RuntimeException ignored) {}
            try { projection.unregisterCallback(this); } catch (RuntimeException ignored) {}
            try { projection.stop(); } catch (RuntimeException ignored) {}
        }
    }

    private void release() {
        Capture old = capture;
        capture = null;
        if (old != null) old.close();
    }
    private void finish(CloudCapture.Session session, String message) {
        CloudCapture.ended(session, message);
        if (capture != null && capture.session != session) return;
        release();
        if (!CloudCapture.running()) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }
    @Override public void onDestroy() {
        if (capture != null) CloudCapture.ended(capture.session, capture.session.name + "共享已停止");
        release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
