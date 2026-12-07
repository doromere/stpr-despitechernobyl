package ru.despitechernobyl.core.npc;

import java.util.Locale;

/**
 * Именованный пресет (шаблон) NPC для быстрого применения в Студии NPC (чистое ядро, без Minecraft).
 */
public final class NpcPreset {

    private final String id;
    private final String label;
    private final NpcStudioData template;

    public NpcPreset(String id, String label, NpcStudioData template) {
        this.id = sanitizeId(id);
        this.label = (label == null || label.trim().isEmpty()) ? this.id : label.trim();
        this.template = template == null ? new NpcStudioData.Builder().build() : template;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public NpcStudioData getTemplate() {
        return template;
    }

    /** Приводит произвольное название к безопасному идентификатору пресета. */
    public static String sanitizeId(String raw) {
        if (raw == null) {
            return "preset";
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lower.length() && sb.length() < 32; i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-') {
                sb.append(c);
            } else if (c == ' ') {
                sb.append('_');
            }
        }
        return sb.length() == 0 ? "preset" : sb.toString();
    }
}
