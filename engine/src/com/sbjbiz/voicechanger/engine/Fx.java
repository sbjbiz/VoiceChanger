package com.sbjbiz.voicechanger.engine;

/**
 * The 23 voices, run in place over 16-bit mono at 48 kHz, 10 ms at a time.
 * Plain Java with no allocation per frame. An effect's state is reset when
 * the effect changes, so one voice's echo never leaks into the next.
 */
final class Fx {

    static final String[] KEYS = {
        "deep", "high", "chipmunk", "giant", "kid",
        "monster", "robot", "alien", "ghost", "demon",
        "echo", "cave", "hall", "underwater",
        "radio", "telephone", "megaphone", "bit8",
        "wobble", "choir", "autotune",
        "female", "male",
    };

    // Positions in KEYS. The effect is matched once per frame, then by number.
    private static final int DEEP = 0;
    private static final int HIGH = 1;
    private static final int CHIPMUNK = 2;
    private static final int GIANT = 3;
    private static final int KID = 4;
    private static final int MONSTER = 5;
    private static final int ROBOT = 6;
    private static final int ALIEN = 7;
    private static final int GHOST = 8;
    private static final int DEMON = 9;
    private static final int ECHO = 10;
    private static final int CAVE = 11;
    private static final int HALL = 12;
    private static final int UNDERWATER = 13;
    private static final int RADIO = 14;
    private static final int TELEPHONE = 15;
    private static final int MEGAPHONE = 16;
    private static final int BIT8 = 17;
    private static final int WOBBLE = 18;
    private static final int CHOIR = 19;
    private static final int AUTOTUNE = 20;
    private static final int FEMALE = 21;
    private static final int MALE = 22;

    static int id(String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return i;
            }
        }
        return -1;
    }

    static boolean known(String key) {
        return id(key) >= 0;
    }

    private final float rate;
    private String current = "";
    private int which = -1;
    private long t;

    private PitchShifter shifter;
    private PitchShifter shifter2;
    private Biquad[] filters;
    private Delay delay;
    private Reverb reverb;
    private FormantShifter formant;
    private PitchTracker tracker;
    private float autoRatio = 1f;
    private float holdValue;
    private int holdCount;

    Fx(int rate) {
        this.rate = rate;
    }

    private void select(String key) {
        current = key;
        which = id(key);
        t = 0;
        shifter = new PitchShifter((int) (rate / 25));
        shifter2 = new PitchShifter((int) (rate / 25));
        delay = null;
        reverb = null;
        formant = null;
        tracker = null;
        filters = null;
        autoRatio = 1f;
        holdCount = 0;
        switch (which) {
            case KID:
                filters = new Biquad[] {Biquad.highPass(rate, 250f, 0.707f)};
                break;
            case GHOST:
                filters = new Biquad[] {Biquad.highPass(rate, 300f, 0.707f)};
                reverb = new Reverb(rate);
                break;
            case DEMON:
            case HALL:
                reverb = new Reverb(rate);
                break;
            case ECHO:
                delay = new Delay((int) (rate * 0.32f));
                break;
            case CAVE:
                delay = new Delay((int) (rate * 0.16f));
                filters = new Biquad[] {Biquad.lowPass(rate, 1800f, 0.707f)};
                break;
            case UNDERWATER:
                filters = new Biquad[] {Biquad.lowPass(rate, 500f, 0.707f), Biquad.lowPass(rate, 500f, 0.707f)};
                break;
            case RADIO:
                filters = new Biquad[] {Biquad.highPass(rate, 450f, 0.707f), Biquad.highPass(rate, 450f, 0.707f),
                    Biquad.lowPass(rate, 2800f, 0.707f), Biquad.lowPass(rate, 2800f, 0.707f)};
                break;
            case TELEPHONE:
                filters = new Biquad[] {Biquad.highPass(rate, 400f, 0.707f), Biquad.highPass(rate, 400f, 0.707f),
                    Biquad.lowPass(rate, 3200f, 0.707f), Biquad.lowPass(rate, 3200f, 0.707f)};
                break;
            case MEGAPHONE:
                filters = new Biquad[] {Biquad.highPass(rate, 700f, 0.707f), Biquad.highPass(rate, 700f, 0.707f),
                    Biquad.lowPass(rate, 3500f, 0.707f), Biquad.lowPass(rate, 3500f, 0.707f)};
                break;
            case AUTOTUNE:
                tracker = new PitchTracker(rate);
                break;
            case FEMALE:
                formant = new FormantShifter(rate, 1.55f, 1.15f);
                break;
            case MALE:
                formant = new FormantShifter(rate, 0.72f, 0.88f);
                break;
            default:
                break;
        }
    }

    void process(String key, short[] s, int n) {
        if (!key.equals(current)) { // once per 10 ms frame
            select(key);
        }
        for (int i = 0; i < n; i++) {
            float x = s[i] / 32768f;
            float y = sample(x);
            s[i] = toShort(limit(y));
            t++;
        }
    }

    private float sample(float x) {
        double sec = t / (double) rate;
        switch (which) {
            case DEEP:
                return shifter.next(x, 0.76f);
            case HIGH:
                return shifter.next(x, 1.33f);
            case CHIPMUNK:
                return shifter.next(x, 1.85f);
            case GIANT:
                return shifter.next(x, 0.5f) * 1.1f;
            case KID:
                return filters[0].next(shifter.next(x, 1.4f)) * 1.15f;
            case MONSTER:
                return drive(shifter.next(x, 0.6f), 2.4f) * 0.45f;
            case ROBOT:
                return (float) (x * Math.sin(2 * Math.PI * 55.0 * sec)) * 1.6f;
            case ALIEN: {
                float ratio = (float) (1.25 * (1 + 0.04 * Math.sin(2 * Math.PI * 6.0 * sec)));
                float y = shifter.next(x, ratio);
                return (0.6f * y + 0.4f * (float) (y * Math.sin(2 * Math.PI * 400.0 * sec))) * 1.4f;
            }
            case GHOST: {
                float y = filters[0].next(shifter.next(x, 0.85f));
                y *= (float) (0.6 + 0.4 * Math.sin(2 * Math.PI * 5.0 * sec));
                return 0.5f * y + 0.6f * reverb.next(y);
            }
            case DEMON: {
                float y = drive(shifter.next(x, 0.55f), 3f);
                return (0.8f * y + 0.3f * reverb.next(y)) * 0.4f;
            }
            case ECHO: {
                float d = delay.read();
                delay.write(x + 0.45f * d);
                return (x + 0.6f * d) * 0.55f;
            }
            case CAVE: {
                float d = delay.read();
                delay.write(x + 0.62f * filters[0].next(d));
                return (0.8f * x + 0.7f * d) * 0.45f;
            }
            case HALL:
                return 0.7f * x + 0.45f * reverb.next(x);
            case UNDERWATER: {
                float ratio = (float) (1 + 0.03 * Math.sin(2 * Math.PI * 1.5 * sec));
                float y = shifter.next(x, ratio);
                return filters[1].next(filters[0].next(y)) * 1.4f;
            }
            case RADIO:
                return drive(chain(x), 4f) * 0.85f;
            case TELEPHONE: {
                float y = drive(chain(x), 2f);
                return Math.round(y * 128f) / 128f;
            }
            case MEGAPHONE:
                return drive(chain(x), 6f) * 0.9f;
            case BIT8: {
                if (holdCount == 0) {
                    holdValue = Math.round(x * 8f) / 8f;
                }
                holdCount = (holdCount + 1) % 6;
                return holdValue;
            }
            case WOBBLE: {
                float ratio = (float) (1 + 0.12 * Math.sin(2 * Math.PI * 0.8 * sec));
                return shifter.next(x, ratio);
            }
            case CHOIR:
                return (0.5f * x + 0.35f * shifter.next(x, 0.7937f) + 0.35f * shifter2.next(x, 1.4983f)) * 1.35f;
            case AUTOTUNE: {
                float target = tracker.push(x);
                if (target > 0f) {
                    autoRatio += (target - autoRatio) * 0.5f;
                }
                return shifter.next(x, autoRatio);
            }
            case FEMALE:
                return formant.next(x) * 1.15f;
            case MALE:
                return formant.next(x) * 0.45f;
            default:
                return x;
        }
    }

    private float chain(float x) {
        float y = x;
        for (Biquad b : filters) {
            y = b.next(y);
        }
        return y;
    }

    private static float drive(float y, float amount) {
        return (float) (Math.tanh(y * amount) / Math.tanh(amount));
    }

    /** Leaves normal levels alone and rounds off what would clip. */
    private static float limit(float y) {
        float a = Math.abs(y);
        if (a <= 0.8f) {
            return y;
        }
        float over = (float) (0.8 + 0.2 * Math.tanh((a - 0.8) / 0.2));
        return y < 0 ? -over : over;
    }

    private static short toShort(float y) {
        float v = y * 32767f;
        if (v > 32767f) {
            v = 32767f;
        } else if (v < -32768f) {
            v = -32768f;
        }
        return (short) v;
    }

    // --- building blocks ---------------------------------------------------------------

    /** Two read taps sweeping a short window at the new speed, faded so they always add to one. */
    static final class PitchShifter {
        private final float[] buf;
        private final int size;
        private final float window;
        private int write;
        private float delay;

        PitchShifter(int window) {
            this.window = window;
            this.size = window * 2;
            this.buf = new float[size];
        }

        float next(float x, float ratio) {
            buf[write] = x;
            delay += 1f - ratio;
            while (delay < 0f) {
                delay += window;
            }
            while (delay >= window) {
                delay -= window;
            }
            float other = delay + window * 0.5f;
            if (other >= window) {
                other -= window;
            }
            float y = tap(delay) * fade(delay) + tap(other) * fade(other);
            write = (write + 1) % size;
            return y;
        }

        private float tap(float d) {
            float pos = write - d;
            if (pos < 0f) {
                pos += size;
            }
            int i = (int) pos % size;
            float f = pos - (int) pos;
            int j = (i + 1) % size;
            return buf[i] * (1f - f) + buf[j] * f;
        }

        private float fade(float d) {
            return 1f - Math.abs(2f * d / window - 1f);
        }
    }

    /** One second-order filter section (RBJ cookbook). */
    static final class Biquad {
        private final float b0;
        private final float b1;
        private final float b2;
        private final float a1;
        private final float a2;
        private float x1;
        private float x2;
        private float y1;
        private float y2;

        private Biquad(double b0, double b1, double b2, double a0, double a1, double a2) {
            this.b0 = (float) (b0 / a0);
            this.b1 = (float) (b1 / a0);
            this.b2 = (float) (b2 / a0);
            this.a1 = (float) (a1 / a0);
            this.a2 = (float) (a2 / a0);
        }

        static Biquad lowPass(float rate, float freq, float q) {
            double w = 2 * Math.PI * freq / rate;
            double alpha = Math.sin(w) / (2 * q);
            double cos = Math.cos(w);
            return new Biquad((1 - cos) / 2, 1 - cos, (1 - cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
        }

        static Biquad highPass(float rate, float freq, float q) {
            double w = 2 * Math.PI * freq / rate;
            double alpha = Math.sin(w) / (2 * q);
            double cos = Math.cos(w);
            return new Biquad((1 + cos) / 2, -(1 + cos), (1 + cos) / 2, 1 + alpha, -2 * cos, 1 - alpha);
        }

        float next(float x) {
            float y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }
    }

    /** A plain delay line of fixed length. */
    static final class Delay {
        private final float[] buf;
        private int pos;

        Delay(int length) {
            buf = new float[Math.max(1, length)];
        }

        float read() {
            return buf[pos];
        }

        void write(float x) {
            buf[pos] = x;
            pos = (pos + 1) % buf.length;
        }
    }

    /** A small Schroeder reverb: four damped combs into two all-passes. */
    static final class Reverb {
        private final float[][] comb;
        private final int[] combPos;
        private final float[] combLow;
        private final float[][] pass;
        private final int[] passPos;

        Reverb(float rate) {
            float k = rate / 44100f;
            int[] combLengths = {1557, 1617, 1491, 1422};
            int[] passLengths = {556, 441};
            comb = new float[4][];
            combPos = new int[4];
            combLow = new float[4];
            for (int i = 0; i < 4; i++) {
                comb[i] = new float[(int) (combLengths[i] * k)];
            }
            pass = new float[2][];
            passPos = new int[2];
            for (int i = 0; i < 2; i++) {
                pass[i] = new float[(int) (passLengths[i] * k)];
            }
        }

        float next(float x) {
            float sum = 0f;
            for (int i = 0; i < 4; i++) {
                float[] b = comb[i];
                float out = b[combPos[i]];
                combLow[i] = out * 0.8f + combLow[i] * 0.2f;
                b[combPos[i]] = x * 0.25f + combLow[i] * 0.84f;
                combPos[i] = (combPos[i] + 1) % b.length;
                sum += out;
            }
            float y = sum;
            for (int i = 0; i < 2; i++) {
                float[] b = pass[i];
                float stored = b[passPos[i]];
                float out = -y + stored;
                b[passPos[i]] = y + stored * 0.5f;
                passPos[i] = (passPos[i] + 1) % b.length;
                y = out;
            }
            return y;
        }
    }

    /**
     * Finds the voice's pitch about every 10 ms (YIN on a 4x decimated copy)
     * and answers the ratio that moves it to the nearest semitone, or 0 when
     * there is no clear pitch.
     */
    static final class PitchTracker {
        private static final int DECIMATE = 4;
        private static final int SIZE = 512;
        private final float decimatedRate;
        private final float[] ring = new float[SIZE];
        private final float[] frame = new float[SIZE];
        private final float[] diff = new float[SIZE / 2];
        private int filled;
        private int head;
        private float acc;
        private int accCount;
        private int sinceUpdate;
        private float lastRatio;

        PitchTracker(float rate) {
            decimatedRate = rate / DECIMATE;
        }

        float push(float x) {
            acc += x;
            if (++accCount < DECIMATE) {
                return 0f;
            }
            ring[head] = acc / DECIMATE;
            head = (head + 1) % SIZE;
            acc = 0f;
            accCount = 0;
            if (filled < SIZE) {
                filled++;
                return 0f;
            }
            if (++sinceUpdate < 120) {
                return lastRatio;
            }
            sinceUpdate = 0;
            for (int i = 0; i < SIZE; i++) {
                frame[i] = ring[(head + i) % SIZE];
            }
            int minLag = (int) (decimatedRate / 600f);
            int maxLag = Math.min(SIZE / 2 - 1, (int) (decimatedRate / 75f));
            int window = SIZE / 2;
            float running = 0f;
            diff[0] = 1f;
            int best = -1;
            for (int tau = 1; tau <= maxLag; tau++) {
                float d = 0f;
                for (int j = 0; j < window; j++) {
                    float e = frame[j] - frame[j + tau];
                    d += e * e;
                }
                running += d;
                diff[tau] = running == 0f ? 1f : d * tau / running;
                if (tau >= minLag && best < 0 && diff[tau] < 0.15f) {
                    best = tau;
                }
                if (best >= 0 && tau > best && diff[tau] > diff[tau - 1]) {
                    break;
                }
            }
            if (best < 0) {
                lastRatio = 0f;
                return 0f;
            }
            while (best + 1 <= maxLag && diff[best + 1] < diff[best]) {
                best++;
            }
            float lag = best;
            if (best > 1 && best < maxLag) {
                float a = diff[best - 1];
                float b = diff[best];
                float c = diff[best + 1];
                float den = a - 2 * b + c;
                if (den != 0f) {
                    lag = best + 0.5f * (a - c) / den;
                }
            }
            double f0 = decimatedRate / lag;
            double midi = 69 + 12 * Math.log(f0 / 440.0) / Math.log(2);
            double target = 440.0 * Math.pow(2, (Math.round(midi) - 69) / 12.0);
            float ratio = (float) (target / f0);
            lastRatio = Math.max(0.89f, Math.min(1.12f, ratio));
            return lastRatio;
        }
    }

    /**
     * Pitch shift that keeps the shape of the voice (its formants), so the
     * result sounds like another person rather than a cartoon. A phase
     * vocoder (1024-point FFT, 4x overlap) moves the harmonics; a cepstral
     * envelope taken from each frame is put back on top, moved by its own
     * smaller ratio. About 16 ms of delay.
     */
    static final class FormantShifter {
        private static final int N = 1024;
        private static final int H = N / 4;
        private static final int OSAMP = N / H;
        private static final int LIFTER = 30;
        private final float pitch;
        private final float formants;
        private final float[] inFifo = new float[N];
        private final float[] outFifo = new float[N];
        private final float[] outAccum = new float[2 * N];
        private final float[] lastPhase = new float[N / 2 + 1];
        private final float[] sumPhase = new float[N / 2 + 1];
        private final float[] anaMag = new float[N / 2 + 1];
        private final float[] anaFreq = new float[N / 2 + 1];
        private final float[] synMag = new float[N / 2 + 1];
        private final float[] synFreq = new float[N / 2 + 1];
        private final float[] env = new float[N / 2 + 1];
        private final float[] window = new float[N];
        private final float[] re = new float[N];
        private final float[] im = new float[N];
        private final float[] cre = new float[N];
        private final float[] cim = new float[N];
        private final Fft fft = new Fft(N);
        private int rover = N - H;

        FormantShifter(float rate, float pitch, float formants) {
            this.pitch = pitch;
            this.formants = formants;
            for (int k = 0; k < N; k++) {
                window[k] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * k / N));
            }
        }

        float next(float x) {
            inFifo[rover] = x;
            float y = outFifo[rover - (N - H)];
            rover++;
            if (rover >= N) {
                rover = N - H;
                frame();
            }
            return y;
        }

        private void frame() {
            double expected = 2 * Math.PI * H / N;
            for (int k = 0; k < N; k++) {
                re[k] = inFifo[k] * window[k];
                im[k] = 0f;
            }
            fft.transform(re, im, false);
            for (int k = 0; k <= N / 2; k++) {
                double mag = 2 * Math.sqrt(re[k] * re[k] + im[k] * im[k]);
                double phase = Math.atan2(im[k], re[k]);
                double d = phase - lastPhase[k];
                lastPhase[k] = (float) phase;
                d -= k * expected;
                long qpd = (long) (d / Math.PI);
                if (qpd >= 0) {
                    qpd += qpd & 1;
                } else {
                    qpd -= qpd & 1;
                }
                d -= Math.PI * qpd;
                d = OSAMP * d / (2 * Math.PI);
                anaMag[k] = (float) mag;
                anaFreq[k] = (float) (k + d);
            }
            envelope();
            java.util.Arrays.fill(synMag, 0f);
            java.util.Arrays.fill(synFreq, 0f);
            for (int k = 0; k <= N / 2; k++) {
                int index = (int) (k * pitch + 0.5f);
                if (index <= N / 2) {
                    synMag[index] += anaMag[k] / env[k];
                    synFreq[index] = anaFreq[k] * pitch;
                }
            }
            for (int k = 0; k <= N / 2; k++) {
                synMag[k] *= envelopeAt(k / formants);
            }
            for (int k = 0; k <= N / 2; k++) {
                double d = synFreq[k] - k;
                d = 2 * Math.PI * d / OSAMP;
                d += k * expected;
                sumPhase[k] += (float) d;
                double phase = sumPhase[k];
                re[k] = (float) (synMag[k] * Math.cos(phase));
                im[k] = (float) (synMag[k] * Math.sin(phase));
            }
            for (int k = N / 2 + 1; k < N; k++) {
                re[k] = 0f;
                im[k] = 0f;
            }
            fft.transform(re, im, true);
            for (int k = 0; k < N; k++) {
                outAccum[k] += 2f * window[k] * re[k] / ((N / 2f) * OSAMP);
            }
            System.arraycopy(outAccum, 0, outFifo, 0, H);
            System.arraycopy(outAccum, H, outAccum, 0, N);
            java.util.Arrays.fill(outAccum, N, 2 * N, 0f);
            System.arraycopy(inFifo, H, inFifo, 0, N - H);
        }

        /** The spectral envelope of this frame: log magnitude, cepstrum, low quefrencies only, and back. */
        private void envelope() {
            for (int k = 0; k < N; k++) {
                int bin = k <= N / 2 ? k : N - k;
                cre[k] = (float) Math.log(Math.max(anaMag[bin], 1e-9f));
                cim[k] = 0f;
            }
            fft.transform(cre, cim, false);
            for (int q = LIFTER; q <= N - LIFTER; q++) {
                cre[q] = 0f;
                cim[q] = 0f;
            }
            fft.transform(cre, cim, false);
            for (int k = 0; k <= N / 2; k++) {
                env[k] = (float) Math.max(Math.exp(cre[k] / N), 1e-6);
            }
        }

        private float envelopeAt(float bin) {
            if (bin <= 0f) {
                return env[0];
            }
            if (bin >= N / 2) {
                return env[N / 2];
            }
            int i = (int) bin;
            float f = bin - i;
            return env[i] * (1f - f) + env[i + 1] * f;
        }
    }

    /** In-place radix-2 FFT, unscaled both ways. */
    static final class Fft {
        private final int n;
        private final int[] rev;
        private final float[] cos;
        private final float[] sin;

        Fft(int n) {
            this.n = n;
            rev = new int[n];
            int bits = Integer.numberOfTrailingZeros(n);
            for (int i = 0; i < n; i++) {
                rev[i] = Integer.reverse(i) >>> (32 - bits);
            }
            cos = new float[n / 2];
            sin = new float[n / 2];
            for (int i = 0; i < n / 2; i++) {
                cos[i] = (float) Math.cos(2 * Math.PI * i / n);
                sin[i] = (float) Math.sin(2 * Math.PI * i / n);
            }
        }

        void transform(float[] re, float[] im, boolean inverse) {
            for (int i = 0; i < n; i++) {
                int j = rev[i];
                if (j > i) {
                    float tr = re[i];
                    re[i] = re[j];
                    re[j] = tr;
                    float ti = im[i];
                    im[i] = im[j];
                    im[j] = ti;
                }
            }
            float sign = inverse ? 1f : -1f;
            for (int size = 2; size <= n; size <<= 1) {
                int half = size >> 1;
                int step = n / size;
                for (int start = 0; start < n; start += size) {
                    for (int k = 0; k < half; k++) {
                        float wr = cos[k * step];
                        float wi = sign * sin[k * step];
                        int a = start + k;
                        int b = a + half;
                        float xr = re[b] * wr - im[b] * wi;
                        float xi = re[b] * wi + im[b] * wr;
                        re[b] = re[a] - xr;
                        im[b] = im[a] - xi;
                        re[a] += xr;
                        im[a] += xi;
                    }
                }
            }
        }
    }
}
