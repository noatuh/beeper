package app.beeper.receiver;

import org.junit.Test;

import static org.junit.Assert.*;

public final class SignalTest {
    @Test public void thresholdAndInvalidInputs() {
        assertEquals(91.44, Signal.RADIUS_FEET * Signal.METERS_PER_FOOT, 1e-10);
        assertEquals(0, Signal.periodMs(300.01));
        assertEquals(0, Signal.periodMs(-1));
        assertEquals(0, Signal.periodMs(Double.NaN));
        assertEquals(0, Signal.periodMs(Double.POSITIVE_INFINITY));
        assertEquals(1800, Signal.periodMs(300));
        assertEquals(150, Signal.periodMs(0));
    }

    @Test public void rateIncreasesAsYouWalkToThePin() {
        for (int distance = 300; distance > 0; distance--) {
            assertTrue(Signal.periodMs(distance) > Signal.periodMs(distance - 1));
        }
    }

    @Test public void requireRecentPreciseFix() {
        assertTrue(Signal.reliable(0, 3));
        assertTrue(Signal.reliable(14_999, 30));
        assertFalse(Signal.reliable(15_000, 2));
        assertFalse(Signal.reliable(-1, 2));
        assertFalse(Signal.reliable(100, 31));
        assertFalse(Signal.reliable(100, Float.NaN));
        assertFalse(Signal.reliable(100, 0));
    }

    @Test public void testSweepAndTone() {
        assertEquals(300, Signal.demoFeet(0), .001);
        assertEquals(0, Signal.demoFeet(Signal.TEST_MS), .001);
        assertTrue(Signal.demoFeet(5000) < Signal.demoFeet(4000));
        short[] samples = Signal.pulse();
        assertEquals(0, samples[0]);
        assertEquals(0, samples[samples.length-1]);
        assertTrue(samples.length * 1000 / Signal.SAMPLE_RATE < Signal.periodMs(0));
        int max = 0;
        int rises = 0;
        for (int i = 1; i < samples.length; i++) {
            max = Math.max(max, Math.abs((int) samples[i]));
            if (samples[i] > 0 && samples[i - 1] <= 0) rises++;
        }
        assertTrue(max > 15000 && max < 30000);
        assertEquals(1960, rises * Signal.SAMPLE_RATE / (double) samples.length, 20);
    }
}
