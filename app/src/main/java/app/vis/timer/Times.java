package app.vis.timer;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class Times {
    static final Locale RU = new Locale("ru", "RU");
    static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", RU);
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM", RU);
    static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("d MMM", RU);

    static String clock(long millis) {
        long sec = millis / 1000;
        return String.format(RU, "%d:%02d", sec / 60, sec % 60);
    }

    static String precise(long millis) {
        return clock(millis) + "," + millis / 100 % 10;
    }

    static String attempts(int n) {
        return n + " " + plural(n, "подход", "подхода", "подходов");
    }

    static String day(LocalDate date) {
        LocalDate today = LocalDate.now();
        if (date.equals(today)) return "Сегодня";
        if (date.equals(today.minusDays(1))) return "Вчера";
        return date.format(DATE) + (today.getYear() == date.getYear() ? "" : " " + date.getYear());
    }

    static String plural(long n, String one, String few, String many) {
        if (n % 100 >= 11 && n % 100 <= 14) return many;
        return switch ((int) (n % 10)) {
            case 1 -> one;
            case 2, 3, 4 -> few;
            default -> many;
        };
    }
}
