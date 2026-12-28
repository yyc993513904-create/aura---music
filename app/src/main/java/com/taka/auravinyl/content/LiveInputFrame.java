package com.taka.auravinyl.content;

import java.util.Arrays;

/** Fixed-size snapshot. The owner serializes access, and uses elapsedRealtime for both clocks. */
final class LiveInputFrame {
    static final int WIDTH = 48;
    static final long STALE_MS = 200;
    private static final long PULSE_MS = 105;
    private final float[] levels = new float[WIDTH];
    private long last = -1, kickAt = -1, snareAt = -1;
    private float kick, snare;

    void clear() {
        last = kickAt = snareAt = -1;
        kick = snare = 0f;
        Arrays.fill(levels, 0f);
    }

    void publish(float[] frame, long now) {
        if (!fresh(now)) clear();
        System.arraycopy(frame, 0, levels, 0, 40);
        if(frame.length>=52)System.arraycopy(frame, 44, levels, 40, 8);
        else Arrays.fill(levels, 40, WIDTH, 0f);
        last = now;
        if (frame[35] > .15f) { kick = frame[35]; kickAt = now; }
        if (frame[36] > .15f) { snare = frame[36]; snareAt = now; }
    }

    boolean fresh(long now) {
        return last >= 0 && now >= last && now - last < STALE_MS;
    }

    boolean read(float[] dst, long now) {
        if (dst.length < 40) throw new IllegalArgumentException("Need 40 floats");
        if (!fresh(now)) {
            if (last >= 0) clear();
            Arrays.fill(dst, 0, Math.min(dst.length, WIDTH), 0f);
            return false;
        }
        System.arraycopy(levels, 0, dst, 0, Math.min(dst.length, WIDTH));
        dst[35] = now - kickAt < PULSE_MS ? kick : 0f;
        dst[36] = now - snareAt < PULSE_MS ? snare : 0f;
        kick = snare = 0f;
        return true;
    }
}
