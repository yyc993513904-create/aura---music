package com.taka.auravinyl.content;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Stateful, single-writer 48 kHz stereo meter. Only the activity and relative
 * energy heads of the local Stream80 models are evaluated. No audio output.
 * Load once on the capture worker. A reset invalidates all previous input.
 */
public final class FiveEar implements AutoCloseable {
    private static final int N = 2048, HOP = 512, BANDS = 128, HISTORY = 49;
    private static final int[] LAGS = {0, 1, 3, 6, 11, 18, 30, 48};
    private final int[] order = new int[N], band = new int[N / 2 + 1];
    private final float[] window = new float[N], cos = new float[N / 2], sin = new float[N / 2];
    private final float[] mono = new float[N], real = new float[N], imag = new float[N];
    private final float[][] past = new float[HISTORY][BANDS];
    private final float[] features = new float[BANDS * 8], power = new float[BANDS];
    private final float[] joint = new float[6], context = new float[6];
    private final float[] a = new float[128 * 24], b = new float[128 * 24];
    private final Layer[] activity, voice;
    private int cursor, available;
    private boolean voiceTurn;
    private float vocal, bass, drums, slowVocal, reference;
    private boolean closed;

    /** Consumes and closes the asset stream. */
    public FiveEar(InputStream weights) throws IOException {
        try (DataInputStream in = new DataInputStream(weights)) {
            if (in.readInt() != 0x46495631) throw new IOException("Invalid FiveEar model");
            activity = new Layer[] {
                new Layer(in, 8, 24, 5, 1), new Layer(in, 24, 40, 5, 2),
                new Layer(in, 40, 48, 5, 2), new Layer(in, 48, 48, 3, 2),
                new Layer(in, 768, 128, 1, 1), new Layer(in, 128, 6, 1, 1)
            };
            voice = new Layer[] {
                new Layer(in, 8, 32, 7, 2), new Layer(in, 32, 48, 5, 2),
                new Layer(in, 48, 48, 3, 2), new Layer(in, 768, 128, 1, 1),
                new Layer(in, 128, 6, 1, 1)
            };
            if (in.read() != -1) throw new IOException("Unexpected FiveEar model length");
        }
        for (int i = 0; i < N; i++) {
            double phase = i * 2 * Math.PI / N;
            order[i] = Integer.reverse(i) >>> 21;
            window[i] = (float) (0.5 - 0.5 * Math.cos(phase));
            if (i < N / 2) {
                cos[i] = (float) Math.cos(phase);
                sin[i] = (float) -Math.sin(phase);
            }
            if (i <= N / 2) {
                band[i] = i < 64 ? i : Math.min(127,
                    64 + (int) (16 * Math.log(i / 64.0) / Math.log(2) + 1e-9));
            }
        }
    }

    /** Interleaved 512 L/R pairs. Output is vocal, bass, drums, optional vocal rise. */
    public void step(short[] block, float[] result) {
        if (closed) throw new IllegalStateException("FiveEar closed");
        if (block == null || block.length != HOP * 2 || result == null || result.length < 3)
            throw new IllegalArgumentException("Expected 512 stereo frames and at least three levels");
        System.arraycopy(mono, HOP, mono, 0, N - HOP);
        float energy = 0f;
        for (int i = 0; i < HOP; i++) {
            float sample = (block[2 * i] + block[2 * i + 1]) / 65536f;
            mono[N - HOP + i] = sample;
            energy += sample * sample;
        }
        float rms = (float) Math.sqrt(energy / HOP);
        if (rms < .0001f) {
            if (available > 0) reset();
            else Arrays.fill(mono, 0f);
            Arrays.fill(result, 0, Math.min(4, result.length), 0f);
            return;
        }
        spectrum();
        // Keep all 10.67 ms history frames. Stagger the two networks so
        // no hop carries two expensive evaluations, even on a cold start.
        if (voiceTurn) run(voice, context);
        else run(activity, joint);
        voiceTurn = !voiceTurn;

        // The two heads measure presence and fractional RMS, respectively.
        // Use the latter with the level of the current mix to preserve dynamics.
        reference += (rms > reference ? .055f : .006f) * (rms - reference);
        float loud = clamp((float) Math.sqrt(rms / Math.max(.06f, 1.35f * reference)));
        float v = .76f * context[2] + .24f * joint[2];
        float share = .7f * context[5] + .3f * joint[5];
        float voiceTarget = loud * clamp((v - .27f) * 1.82f) * clamp(.18f + share * 1.65f);
        float bassTarget = loud * clamp((joint[1] - .05f) * 1.8f) * clamp(.11f + joint[4] * 1.28f);
        float drumTarget = loud * clamp((joint[0] - .08f) * 1.54f) * clamp(.10f + joint[3] * 1.28f);
        vocal += (voiceTarget > vocal ? .32f : .14f) * (voiceTarget - vocal);
        bass += (bassTarget > bass ? .52f : .22f) * (bassTarget - bass);
        drums += (drumTarget > drums ? .76f : .31f) * (drumTarget - drums);
        slowVocal += .084f * (vocal - slowVocal);
        result[0] = vocal;
        result[1] = bass;
        result[2] = drums;
        if (result.length > 3) result[3] = clamp((vocal - slowVocal - .085f) * 2.5f);
    }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    private void spectrum() {
        for (int i = 0; i < N; i++) real[order[i]] = mono[i] * window[i];
        Arrays.fill(imag, 0f);
        for (int h = 1; h < N; h <<= 1) {
            int stride = N / (2 * h);
            for (int p = 0; p < N; p += 2 * h) {
                for (int j = p, k = 0; j < p + h; j++, k += stride) {
                    int z = j + h;
                    float r = real[z] * cos[k] - imag[z] * sin[k];
                    float u = real[z] * sin[k] + imag[z] * cos[k];
                    real[z] = real[j] - r;
                    imag[z] = imag[j] - u;
                    real[j] += r;
                    imag[j] += u;
                }
            }
        }
        Arrays.fill(power, 0f);
        float total = 1e-6f;
        for (int i = 0; i <= N / 2; i++) {
            float p = real[i] * real[i] + imag[i] * imag[i];
            power[band[i]] += p;
            total += p;
        }
        for (int i = 0; i < BANDS; i++) {
            float f = (float) Math.log1p(60 * Math.sqrt(power[i] / total));
            past[cursor][i] = features[8 * i] = f;
        }
        for (int j = 1; j < 8; j++) {
            float[] prev = past[(cursor + HISTORY - Math.min(available, LAGS[j])) % HISTORY];
            for (int i = 0; i < BANDS; i++) features[8 * i + j] = prev[i] - features[8 * i];
        }
        cursor = (cursor + 1) % HISTORY;
        available = Math.min(HISTORY - 1, available + 1);
    }

    private void run(Layer[] layers, float[] output) {
        float[] src = features, dst = a;
        int width = BANDS;
        for (int i = 0; i < layers.length - 1; i++) {
            Layer layer = layers[i];
            if (i == layers.length - 2) width = 1; // Flatten F x C before dense projection.
            width = layer.apply(src, width, dst, true);
            src = dst;
            dst = (dst == a) ? b : a;
        }
        layers[layers.length - 1].apply(src, 1, output, false);
        for (int i = 0; i < output.length; i++) output[i] = (float) (1 / (1 + Math.exp(-output[i])));
    }

    private static final class Layer {
        final int in, out, kernel, stride;
        final float[] weights, bias;
        Layer(DataInputStream stream, int in, int out, int kernel, int stride) throws IOException {
            this.in = in;
            this.out = out;
            this.kernel = kernel;
            this.stride = stride;
            weights = new float[in * kernel * out];
            bias = new float[out];
            byte[] data = new byte[(weights.length + out) * 4];
            stream.readFully(data);
            ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(bias).get(weights);
            for (float x : weights) if (!Float.isFinite(x)) throw new IOException("Bad weights");
            for (float x : bias) if (!Float.isFinite(x)) throw new IOException("Bad bias");
        }
        int apply(float[] src, int width, float[] dst, boolean relu) {
            int count = width / stride;
            for (int j = 0, base = 0; j < count; j++, base += out) {
                System.arraycopy(bias, 0, dst, base, out);
                int start = (j * stride - kernel / 2) * in;
                int end = Math.min(start + kernel * in, width * in);
                for (int i = Math.max(start, 0); i < end; i++) {
                    float x = src[i];
                    if (x == 0f) continue;
                    int w = (i - start) * out;
                    for (int c = 0; c < out; c++) dst[base + c] += x * weights[w + c];
                }
                if (relu) {
                    for (int c = base; c < base + out; c++) dst[c] = Math.max(0f, dst[c]);
                }
            }
            return count;
        }
    }

    public void reset() {
        Arrays.fill(mono, 0f);
        Arrays.fill(real, 0f);
        Arrays.fill(imag, 0f);
        Arrays.fill(power, 0f);
        Arrays.fill(features, 0f);
        for (float[] row : past) Arrays.fill(row, 0f);
        Arrays.fill(joint, 0f);
        Arrays.fill(context, 0f);
        Arrays.fill(a, 0f);
        Arrays.fill(b, 0f);
        cursor = available = 0;
        voiceTurn = false;
        reference = vocal = bass = drums = slowVocal = 0f;
    }

    @Override public void close() {
        reset();
        closed = true;
    }
}
