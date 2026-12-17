package app.vis.timer;

import org.junit.Test;
import static java.util.Arrays.asList;
import static org.junit.Assert.*;
import static app.vis.timer.MotionStop.Sensitivity.*;

public class SessionTest {
    @Test public void allDelaysAndBoundaries() {
        for (int delay = 0; delay <= 10; delay++) {
            Session s = new Session(500, 3000, delay, NORMAL, 0, 0);
            assertEquals(3000 + 1000 * delay, s.wallStartMs);
            for (int i = delay; i > 0; i--) {
                long t = s.startMs - i * 1000;
                assertEquals(asList(String.valueOf(i)), s.cue(t));
                assertNull(s.cue(t + 999));
            }
            assertEquals(asList("start_0"), s.cue(s.startMs));
            assertNull(s.cue(s.startMs + 4999));
            assertEquals(asList("5"), s.cue(s.startMs + 5000));
            assertNull(s.cue(s.startMs + 5001));
            assertEquals(asList("10"), s.cue(s.startMs + 10047));
            assertEquals(asList("at30_0"), s.cue(s.startMs + 30000));
            assertEquals(asList("35"), s.cue(s.startMs + 35000));
            assertEquals(asList("at60_0"), s.cue(s.startMs + 60000));
        }
    }

    @Test public void skipMissedCues() {
        Session s = new Session(100, 100, 0, NORMAL, 0, 0);
        assertNull(s.cue(6400));
        assertEquals(asList("10"), s.cue(10100));
    }

    @Test public void noStopWhileClimbingOrSwinging() {
        MotionStop m = new MotionStop(NORMAL);
        for (int t = -10000; t < 3400; t += 20) {
            assertFalse(m.sample(t, t % 300 < 100 ? .16 : 2.8));
        }
        for (int t = 3400; t < 10000; t += 20) {
            assertFalse(m.sample(t,t < 4200 ? 1 : 1 + .35 * Math.sin(t / 250.0)));
        }
        for (int t = 10000; t < 11000; t += 20) assertFalse(m.sample(t, 2));
    }

    private MotionStop armed(MotionStop.Sensitivity level) {
        MotionStop m = new MotionStop(level);
        for (int t = 0; t <= 2200; t += 20) assertFalse(m.sample(t, 1));
        return m;
    }

    @Test public void landingNeedsDropAndImpact() {
        MotionStop m = armed(NORMAL);
        assertFalse(m.sample(2220,.1));
        assertFalse(m.sample(2240,2.1));
        assertFalse(m.sample(2260,1.0));
        for (int t = 2400; t < 2600; t += 20) assertFalse(m.sample(t,.3));
        assertTrue(m.sample(2600,1.9));
    }

    @Test public void deliberateShake() {
        MotionStop m = armed(NORMAL);
        assertFalse(m.sample(2300,2.1));
        assertFalse(m.sample(2350,1));
        assertFalse(m.sample(2500,2.1));
        assertFalse(m.sample(2550,1));
        assertTrue(m.sample(2700,2.1));
    }

    @Test public void gapsAndOldDropsDoNotTrigger() {
        MotionStop m = armed(NORMAL);
        assertFalse(m.sample(2220,.1));
        assertFalse(m.sample(2280,.1));
        assertFalse(m.sample(2500,1));
        assertFalse(m.sample(2700,1));
        assertFalse(m.sample(2800,2.2));
        assertFalse(m.sample(3000,.1));
        assertFalse(m.sample(3050,.1));
        assertFalse(m.sample(3400,2.2));
    }

    @Test public void sensitivityChangesThreshold() {
        for (MotionStop.Sensitivity level : MotionStop.Sensitivity.values()) {
            MotionStop m = armed(level);
            assertFalse(m.sample(2300,.65));
            assertFalse(m.sample(2400,.65));
            assertEquals(level == HIGH,m.sample(2500,1.6));
        }
    }

    @Test public void durationAndGrammar() {
        assertEquals("1:00,9",Times.precise(60999));
        assertEquals("2 подхода",Times.attempts(2));
        assertEquals("11 подходов",Times.attempts(11));
        assertEquals("21 подход",Times.attempts(21));
        assertEquals(asList("time_41","pause","save"), Speech.result(41010, 0, false));
        assertEquals(asList("result","100","20","two","few","pause","save"), Speech.result(122000, 0, false));
        assertEquals(asList("short","pause","save"), Speech.result(100, 0, false));
    }

    @Test public void recordIsStrictAndAnnouncedOnce() {
        Session s = new Session(500, 3000, 5, NORMAL, 40000, 0);
        assertEquals(asList("40"), s.cue(s.startMs + 40000));
        assertEquals(asList("time_40","pause","save"), s.result(40000));
        assertEquals(asList("finish_0"), s.cue(s.startMs + 42000));
        assertEquals(asList("at45_0"), s.cue(s.startMs + 45000));
        assertEquals(asList("50"), s.cue(s.startMs + 50000));
        assertEquals(asList("time_50","pause","save"), s.result(50000));
    }

    @Test public void recordReplacesOrdinaryCheer() {
        Session s = new Session(0, 0, 0, NORMAL, 29899, 1);
        assertEquals(asList("30","pause","record_1"), s.cue(30000));
        assertNull(s.cue(32000));
        assertEquals(asList("35"), s.cue(35000));
    }

    @Test public void earlyDismountStillCongratulates() {
        Session s = new Session(0, 0, 0, NORMAL, 23456, 2);
        assertEquals("finish_0", s.result(23457).get(0));
        assertEquals("time_23", s.result(23456).get(0));
        assertEquals("time_24", new Session(0, 0, 0, NORMAL, 0, 0).result(24000).get(0));
    }

    @Test public void differentSessionsHaveDifferentEncouragement() {
        for (int seconds : new int[]{30,45,60,75,90,105}) {
            java.util.Set<String> heard = new java.util.HashSet<>();
            for (int turn = 0; turn < 6; turn++) {
                heard.add(Speech.cue(seconds, turn, false, false).toString());
            }
            assertEquals(6, heard.size());
        }
    }

    private long bytes(java.util.List<String> clips) {
        java.io.File voice = new java.io.File("src/main/assets/voice");
        if (!voice.isDirectory()) voice = new java.io.File("app/src/main/assets/voice");
        long count = 0;
        for (String id : clips) {
            long length = id.equals("pause") ? 8000 : new java.io.File(voice, id+".pcm").length();
            assertTrue(id, length > 0);
            count += length;
        }
        return count;
    }

    @Test public void allPromptsBundledAndFitSlots() {
        for (int turn = 0; turn < 12; turn++) {
            for (int s = -10; s <= 0; s++) {
                assertTrue(bytes(Speech.cue(s, turn, false, false)) < 48000);
            }
            for (int s = 5; s <= 600; s += 5) {
                for (boolean record : new boolean[]{true, false}) {
                    java.util.List<String> cues = Speech.cue(s, turn, record, false);
                    assertTrue(cues.toString(), bytes(cues) < 48000*5);
                }
            }
        }
        for (int s = 0; s <= 3600; s++) {
            assertTrue(bytes(Speech.result(1000L*s, s%12, true)) < 48000*12);
        }
    }
}
