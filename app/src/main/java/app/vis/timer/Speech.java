package app.vis.timer;

import java.util.ArrayList;
import java.util.List;

/** Clip names match tools/voice.py. A pause separates the count from encouragement. */
final class Speech {
    static List<String> cue(int seconds, int turn, boolean record, boolean nearBest) {
        List<String> clips = new ArrayList<>();
        if (seconds == 0) {
            clips.add("start_" + turn % 3);
            return clips;
        }
        boolean milestone = seconds == 30 || seconds == 45 || seconds == 60;
        if (milestone && !record && !nearBest) {
            clips.add("at" + seconds + "_" + turn % 6);
            return clips;
        }
        if (seconds <= 300) clips.add(String.valueOf(Math.abs(seconds)));
        else number(clips, seconds, false);

        if (record) {
            clips.add("pause");
            clips.add("record_" + (seconds <= 120 ? turn % 6 : 4));
        } else if (!nearBest && seconds > 60 && seconds % 15 == 0) {
            clips.add("pause");
            clips.add("cheer_" + ((turn * 5 + seconds / 15 - 5) % 12));
        }
        return clips;
    }

    static List<String> result(long millis, int turn, boolean record) {
        int seconds = (int) (millis / 1000);
        List<String> clips = new ArrayList<>();
        if (record) {
            clips.add("finish_" + (turn + 1) % 3);
            clips.add("pause");
        }
        if (seconds == 0) {
            clips.add("short");
        } else if (seconds <= 120) {
            clips.add("time_" + seconds);
        } else {
            clips.add("result");
            number(clips, seconds, true);
            clips.add(Times.plural(seconds, "second", "few", "many"));
        }
        clips.add("pause");
        clips.add("save");
        return clips;
    }

    private static void number(List<String> clips, int n, boolean duration) {
        if (n >= 1000) {
            int k = n / 1000;
            group(clips, k, "one_thousand", "two");
            clips.add(Times.plural(k, "thousand", "thousands_few", "thousands"));
        }
        group(clips, n % 1000, duration ? "one" : "1", duration ? "two" : "2");
    }

    private static void group(List<String> clips, int n, String one, String two) {
        if (n >= 100) clips.add(String.valueOf(n / 100 * 100));
        n %= 100;
        if (n >= 20) {
            clips.add(String.valueOf(n / 10 * 10));
            n %= 10;
        }
        if (n != 0) clips.add(n == 1 ? one : n == 2 ? two : String.valueOf(n));
    }
}
