package app.vis.timer;

import java.util.List;

final class Session {
    final long startMs;
    final long wallStartMs;
    final MotionStop motion;
    private final long best;
    private final int turn;
    private int lastCue = Integer.MIN_VALUE;
    private long recordAt = -1;

    Session(long now, long wallNow, int delay, MotionStop.Sensitivity level, long best, int turn) {
        startMs = now + delay * 1000L;
        wallStartMs = wallNow + delay * 1000L;
        motion = new MotionStop(level);
        this.best = best;
        this.turn = turn;
    }

    // Negative seconds represent the countdown, including its initial number.
    int seconds(long now) {
        return (int) Math.floorDiv(now - startMs, 1000L);
    }

    private boolean newRecord(long elapsed) {
        return best > 0 && elapsed > best;
    }

    List<String> cue(long now) {
        int s = seconds(now);
        if (s == lastCue) return null;
        lastCue = s;
        long elapsed = now - startMs;
        boolean announce = recordAt < 0 && newRecord(elapsed);
        // Keep five-second marks audible. In the gap, use a short congratulations
        // only after the previous count has finished and before the next count.
        if (s > 0 && s % 5 != 0) {
            if (!announce || s % 5 != 2 || s > 300) return null;
            recordAt = elapsed;
            return java.util.Collections.singletonList("finish_" + turn % 3);
        }
        if (announce) recordAt = elapsed;
        boolean nearBest = best >= elapsed && best < elapsed + 2100 && best > 0;
        return Speech.cue(s, turn, announce, nearBest);
    }

    List<String> result(long duration) {
        // A dismount can interrupt the announcement or precede the next spoken mark.
        boolean celebrate = newRecord(duration) && (recordAt < 0 || duration - recordAt < 1600);
        return Speech.result(duration, turn, celebrate);
    }
}
