package ru.despitechernobyl.core.quest;

import java.util.Locale;

/**
 * Ограничение по игровому времени суток для условий диалогов и правил входа.
 */
public enum TimeOfDayFilter {
    ANY("any", "Любое время"),
    DAY_ONLY("day", "Только днём"),
    NIGHT_ONLY("night", "Только ночью");

    private final String id;
    private final String label;

    TimeOfDayFilter(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public boolean matches(boolean isNight) {
        if (this == DAY_ONLY) {
            return !isNight;
        }
        if (this == NIGHT_ONLY) {
            return isNight;
        }
        return true;
    }

    public TimeOfDayFilter next() {
        if (this == ANY) {
            return DAY_ONLY;
        }
        if (this == DAY_ONLY) {
            return NIGHT_ONLY;
        }
        return ANY;
    }

    public static TimeOfDayFilter fromId(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return ANY;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        if ("day".equals(norm) || "day_only".equals(norm)) {
            return DAY_ONLY;
        }
        if ("night".equals(norm) || "night_only".equals(norm)) {
            return NIGHT_ONLY;
        }
        return ANY;
    }
}
