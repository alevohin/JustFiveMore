package app.vis.timer;

/** Each sample is a timestamp relative to the start of the hang and a magnitude in g. */
final class MotionStop {
    enum Sensitivity {
        LOW(0.38, 1.95), NORMAL(0.55, 1.65), HIGH(0.70, 1.42);

        final double drop, impact;
        Sensitivity(double drop, double impact) {
            this.drop = drop;
            this.impact = impact;
        }
    }

    private final Sensitivity level;
    private long stillSince = -1;
    private boolean armed;
    private long previous = -1;
    private long fallingSince = -1, lastDrop = -1;
    private long firstPeak = -1, lastPeak = -1;
    private int peaks;
    private boolean inPeak;

    MotionStop(Sensitivity level) {
        this.level = level;
    }

    boolean sample(long ms, double g) {
        if (ms < 1500 || ms <= previous) return false;
        if (ms - previous > 250) {
            stillSince = fallingSince = lastDrop = -1;
            peaks = 0;
            inPeak = false;
        }
        previous = ms;
        // Don't arm on the jump up to the bar. Wait for a short quiet interval first.
        if (!armed) {
            if (Math.abs(g - 1) > 0.22) stillSince = -1;
            else if (stillSince < 0) stillSince = ms;
            armed = stillSince >= 0 && ms - stillSince >= 500;
            return false;
        }

        // Brief unloading followed by landing. Ignore isolated low samples.
        if (g < level.drop) {
            if (fallingSince < 0) fallingSince = ms;
            if (ms - fallingSince >= 35) lastDrop = ms;
        } else {
            fallingSince = -1;
        }
        if (g < 1.22) inPeak = false;
        if (g < level.impact) return false;
        if (lastDrop >= 0 && ms - lastDrop <= 450) return true;

        // A deliberate shake also works after a slow dismount. A sustained peak counts once.
        if (!inPeak && (lastPeak < 0 || ms - lastPeak >= 100)) {
            if (peaks == 0 || ms - firstPeak > 1150) {
                firstPeak = ms;
                peaks = 0;
            }
            lastPeak = ms;
            inPeak = true;
            peaks++;
        }
        return peaks >= 3;
    }
}
