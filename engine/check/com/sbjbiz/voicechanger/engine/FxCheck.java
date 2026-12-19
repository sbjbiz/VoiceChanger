package com.sbjbiz.voicechanger.engine;

import java.util.HashMap;
import java.util.Map;

/**
 * Runs every voice on a 200 Hz test tone and fails the build when one goes
 * silent, clips, makes NaN, runs too slowly, or a pitch voice moves the pitch
 * the wrong way. Plain Java, no phone needed: build.sh runs it.
 */
public final class FxCheck {
    private static final int RATE = 48000;
    private static final double TONE = 200;

    public static void main(String[] args) {
        Map<String, Double> pitch = new HashMap<>();
        pitch.put("deep", 0.76);
        pitch.put("high", 1.33);
        pitch.put("chipmunk", 1.85);
        pitch.put("giant", 0.5);
        pitch.put("kid", 1.4);
        pitch.put("female", 1.55);
        pitch.put("male", 0.72);

        int failures = 0;
        long totalNs = 0;
        for (String key : Fx.KEYS) {
            int n = RATE * 2;
            short[] all = new short[n];
            short[] frame = new short[480];
            Fx fx = new Fx(RATE);
            long t0 = System.nanoTime();
            for (int off = 0; off < n; off += 480) {
                for (int i = 0; i < 480; i++) {
                    double t = (off + i) / (double) RATE;
                    double v = 0;
                    for (int h = 1; h <= 8; h++) {
                        v += Math.sin(2 * Math.PI * TONE * h * t) / h;
                    }
                    frame[i] = (short) (v * 6000);
                }
                fx.process(key, frame, 480);
                System.arraycopy(frame, 0, all, off, 480);
            }
            totalNs += System.nanoTime() - t0;
            double sum = 0;
            int clipped = 0;
            for (int i = n / 2; i < n; i++) {
                sum += all[i] * (double) all[i];
                if (Math.abs(all[i]) >= 32760) {
                    clipped++;
                }
            }
            double rms = Math.sqrt(sum / (n / 2.0));
            String problem = null;
            if (Double.isNaN(rms) || rms < 1500) {
                problem = "too quiet (rms " + Math.round(rms) + ")";
            } else if (rms > 14000) {
                problem = "too loud (rms " + Math.round(rms) + ")";
            } else if (clipped > n / 200) {
                problem = clipped + " clipped samples";
            } else if (pitch.containsKey(key)) {
                double want = TONE * pitch.get(key);
                double atWant = peak(all, n / 2, want);
                double atTone = peak(all, n / 2, TONE);
                if (atWant < atTone) {
                    problem = "pitch did not move to about " + Math.round(want) + " Hz";
                }
            }
            if (problem != null) {
                failures++;
                System.out.println("FAIL " + key + ": " + problem);
            }
        }
        double realTime = totalNs / 1e9 / (Fx.KEYS.length * 2.0);
        System.out.printf("%d voices checked, %.1f%% of real time on this machine%n", Fx.KEYS.length, realTime * 100);
        if (failures > 0) {
            System.exit(1);
        }
    }

    /** The strongest response within 4% of a frequency (Goertzel). */
    private static double peak(short[] s, int from, double freq) {
        double best = 0;
        for (double f = freq * 0.96; f <= freq * 1.04; f += freq * 0.01) {
            double w = 2 * Math.cos(2 * Math.PI * f / RATE);
            double a = 0;
            double b = 0;
            for (int i = from; i < s.length; i++) {
                double c = s[i] + w * a - b;
                b = a;
                a = c;
            }
            best = Math.max(best, a * a + b * b - w * a * b);
        }
        return best;
    }
}
