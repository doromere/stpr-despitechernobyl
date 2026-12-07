package ru.despitechernobyl.core.scene;

/**
 * Режим воспроизведения скриптовой сцены (чистое ядро, без Minecraft).
 */
public enum SceneMode {
    IN_DIALOG("in_dialog", "Внутри диалога"),
    FULLSCREEN("fullscreen", "Полноэкранная катсцена");

    private final String id;
    private final String labelRu;

    SceneMode(String id, String labelRu) {
        this.id = id;
        this.labelRu = labelRu;
    }

    public String getId() {
        return id;
    }

    public String getLabelRu() {
        return labelRu;
    }

    public SceneMode toggle() {
        return this == IN_DIALOG ? FULLSCREEN : IN_DIALOG;
    }

    public static SceneMode fromId(String id) {
        if (id != null) {
            for (SceneMode m : values()) {
                if (m.id.equalsIgnoreCase(id.trim())) {
                    return m;
                }
            }
        }
        return FULLSCREEN;
    }
}
