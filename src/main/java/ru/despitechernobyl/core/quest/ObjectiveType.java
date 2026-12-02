package ru.despitechernobyl.core.quest;

import java.util.Locale;

/**
 * Типы базовых целей стадии квеста. Проверки состояния (%) намеренно исключены.
 */
public enum ObjectiveType {
    COLLECT_ITEM("collect_item"),
    TALK_NPC("talk_npc"),
    VISIT_AREA("visit_area"),
    MEASURE_ANOMALY("measure_anomaly"),
    STUDY_ARTIFACT("study_artifact"),
    CRAFT_ITEM("craft_item"),
    KILL_ENTITY("kill_entity");

    private final String id;

    ObjectiveType(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public static ObjectiveType fromId(String raw) {
        if (raw != null) {
            String norm = raw.trim().toLowerCase(Locale.ROOT);
            for (ObjectiveType t : values()) {
                if (t.id.equals(norm) || t.name().toLowerCase(Locale.ROOT).equals(norm)) {
                    return t;
                }
            }
        }
        return COLLECT_ITEM;
    }
}
