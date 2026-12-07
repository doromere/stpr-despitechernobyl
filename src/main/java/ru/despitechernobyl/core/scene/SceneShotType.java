package ru.despitechernobyl.core.scene;

/**
 * Тип кадра скриптовой сцены (чистое ядро, без Minecraft).
 */
public enum SceneShotType {
    LOOK_AT_NPC("look_at_npc", "Наезд на NPC"),
    LOOK_AT_POINT("look_at_point", "Наезд на точку / блок"),
    FLY_POINT("fly_point", "Пролёт камеры (точка)");

    private final String id;
    private final String labelRu;

    SceneShotType(String id, String labelRu) {
        this.id = id;
        this.labelRu = labelRu;
    }

    public String getId() {
        return id;
    }

    public String getLabelRu() {
        return labelRu;
    }

    public SceneShotType next() {
        SceneShotType[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static SceneShotType fromId(String id) {
        if (id != null) {
            for (SceneShotType t : values()) {
                if (t.id.equalsIgnoreCase(id.trim())) {
                    return t;
                }
            }
        }
        return LOOK_AT_POINT;
    }
}
