package app.beeper.receiver;

/** The live receiver and the bench test use the same timing and piezo waveform. */
final class Signal {
    static final double RADIUS_FEET = 300;
    static final double METERS_PER_FOOT = .3048;
    static final int STALE_MS = 15_000;
    static final int SAMPLE_RATE = 48_000;
    static final int TEST_MS = 9_000;

    static boolean reliable(long ageMs, float accuracyMeters) {
        return ageMs >= 0 && ageMs < STALE_MS && accuracyMeters > 0 && accuracyMeters <= 30;
    }

    static boolean inRange(double feet) {
        return feet >= 0 && feet <= RADIUS_FEET;
    }

    /** Onset-to-onset, not the gap after the tone. Zero means silence. */
    static int periodMs(double feet) {
        if (!inRange(feet)) return 0;
        return 150 + (int) Math.round(1650 * Math.pow(feet / RADIUS_FEET, 1.35));
    }

    static double demoFeet(long elapsedMs) {
        return RADIUS_FEET * Math.max(0, 1 - elapsedMs / (TEST_MS - 900.0));
    }

    static short[] pulse() {
        // A small piezo transducer briefly overshoots on attack, then rings down.
        short[] pcm = new short[SAMPLE_RATE * 78 / 1000];
        double phase = 0;
        for (int i = 0; i < pcm.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            phase += 2 * Math.PI * (1960 + 62 * Math.exp(-t / .002)) / SAMPLE_RATE;
            double level = Math.min(1, t / .0012) * (.84 + .16 * Math.exp(-t / .009));
            if (t > .056) level *= Math.exp(- (t - .056) / .004);
            level *= Math.min(1, (pcm.length - 1 - i) / 80.0);
            double wave = Math.sin(phase) + .13 * Math.sin(2 * phase) + .07 * Math.sin(3 * phase);
            pcm[i] = (short) (21500 * level * wave);
        }
        return pcm;
    }

    private Signal() {}
}
