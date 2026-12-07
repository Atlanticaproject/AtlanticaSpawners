package ru.atlantica.spawners.core;

import java.util.Locale;

public final class TimeFormat {

    private TimeFormat() {
    }

    /**
     * Compact countdown: 59:59 or 1:00:00.
     */
    public static String remaining(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long rest = seconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest);
        }
        return String.format(Locale.ROOT, "%02d:%02d", minutes, rest);
    }

    /**
     * Human wording for config values, e.g. 60 -> "60 мин", 90 -> "1 ч 30 мин".
     */
    public static String minutes(int minutes) {
        if (minutes < 60) {
            return minutes + " мин";
        }
        int hours = minutes / 60;
        int rest = minutes % 60;
        return rest == 0 ? hours + " ч" : hours + " ч " + rest + " мин";
    }
}
