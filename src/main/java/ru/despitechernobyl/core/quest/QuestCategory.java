package ru.despitechernobyl.core.quest;

import java.util.Locale;

/**
 * Категория квеста: сюжетный (жёлтый акцент) или побочный (белый акцент).
 */
public enum QuestCategory {
    MAIN("main", "Сюжет", 0xFFE8B84A),
    SIDE("side", "Побочный", 0xFFEAEAEA);

    private final String id;
    private final String label;
    private final int color;

    QuestCategory(String id, String label, int color) {
        this.id = id;
        this.label = label;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public int getColor() {
        return color;
    }

    public static QuestCategory fromId(String raw) {
        if (raw != null) {
            String norm = raw.trim().toLowerCase(Locale.ROOT);
            for (QuestCategory cat : values()) {
                if (cat.id.equals(norm) || cat.name().toLowerCase(Locale.ROOT).equals(norm)) {
                    return cat;
                }
            }
        }
        return SIDE;
    }
}
