package ru.despitechernobyl.core.pda;

/**
 * Все 12 клипов 60 FPS анимации 3D-ПДА (10 из .glb + 2 синтезированных tab_prev / zoom_tab_prev для нижней кнопки).
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public enum PdaClipId {
    DRAW("draw", false, false),
    IDLE("idle", true, false),
    HOLSTER("holster", false, false),
    TAB_NEXT("tab_next", false, false),
    TAB_PREV("tab_prev", false, false),
    MAP_CLICK("map_click", false, false),
    ZOOM_IN("zoom_in", false, true),
    ZOOM_IDLE("zoom_idle", true, true),
    ZOOM_TAB_NEXT("zoom_tab_next", false, true),
    ZOOM_TAB_PREV("zoom_tab_prev", false, true),
    ZOOM_MAP_CLICK("zoom_map_click", false, true),
    ZOOM_OUT("zoom_out", false, false);

    public final String key;
    public final boolean looping;
    public final boolean zoomed;

    PdaClipId(String key, boolean looping, boolean zoomed) {
        this.key = key;
        this.looping = looping;
        this.zoomed = zoomed;
    }

    public static PdaClipId fromKey(String key) {
        if (key == null) {
            return null;
        }
        String low = key.trim().toLowerCase();
        for (PdaClipId id : values()) {
            if (id.key.equals(low)) {
                return id;
            }
        }
        return null;
    }
}
