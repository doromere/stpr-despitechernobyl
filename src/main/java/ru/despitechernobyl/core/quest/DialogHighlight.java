package ru.despitechernobyl.core.quest;

import java.util.Locale;

/**
 * Подсветка варианта ответа в диалоге NPC: обычная, сюжетная (жёлтый) или побочная (белый).
 */
public enum DialogHighlight {
    NONE(0, 0xFFD0D4DC),
    MAIN_QUEST(1, 0xFFE8B84A),
    SIDE_QUEST(2, 0xFFF2F2F2);

    private final int code;
    private final int color;

    DialogHighlight(int code, int color) {
        this.code = code;
        this.color = color;
    }

    public int getCode() {
        return code;
    }

    public int getColor() {
        return color;
    }

    public static DialogHighlight fromCode(int code) {
        for (DialogHighlight h : values()) {
            if (h.code == code) {
                return h;
            }
        }
        return NONE;
    }

    public static DialogHighlight fromId(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return NONE;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        if ("main".equals(norm) || "main_quest".equals(norm) || "story".equals(norm)) {
            return MAIN_QUEST;
        }
        if ("side".equals(norm) || "side_quest".equals(norm) || "quest".equals(norm)) {
            return SIDE_QUEST;
        }
        return NONE;
    }

    public static DialogHighlight fromCategory(QuestCategory category) {
        if (category == QuestCategory.MAIN) {
            return MAIN_QUEST;
        }
        if (category == QuestCategory.SIDE) {
            return SIDE_QUEST;
        }
        return NONE;
    }
}
