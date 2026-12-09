package tz.training.telemetry.ingest;

import tz.training.telemetry.domain.Tag;

/** Pure functions for signal processing. No Spring, easy to unit test. */
public final class Scaling {

    private Scaling() {
    }

    /**
     * Linear scaling raw -> engineering units:
     * <pre>eng = engMin + (raw - rawMin) * (engMax - engMin) / (rawMax - rawMin)</pre>
     * Example: raw 13824 of 0..27648 counts -> 50.0 % when eng range is 0..100.
     * We do NOT clamp: a value outside the range is information (sensor fault, over-range).
     */
    public static double linear(double raw, double rawMin, double rawMax, double engMin, double engMax) {
        if (rawMax == rawMin) {
            throw new IllegalArgumentException("rawMin and rawMax must differ");
        }
        return engMin + (raw - rawMin) * (engMax - engMin) / (rawMax - rawMin);
    }

    public static double toEngineering(Tag tag, double raw) {
        return linear(raw, tag.getRawMin(), tag.getRawMax(), tag.getEngMin(), tag.getEngMax());
    }

    /** Inverse scaling, used by the simulator to fake PLC raw counts. */
    public static double toRaw(Tag tag, double eng) {
        return linear(eng, tag.getEngMin(), tag.getEngMax(), tag.getRawMin(), tag.getRawMax());
    }

    /**
     * Deadband filter: true if the new value differs enough from the last STORED value.
     * {@code |new - last| < deadband} means "not interesting, skip".
     */
    public static boolean passesDeadband(Double lastStored, double newValue, double deadband) {
        if (lastStored == null) {
            return true;
        }
        return Math.abs(newValue - lastStored) >= deadband;
    }
}
