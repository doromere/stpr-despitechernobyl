package ru.despitechernobyl.core.npc;

import java.util.Set;

/**
 * Индивидуальные условия видимости и доступности NPC для игрока (чистое ядро, без Minecraft):
 * по флагам квестов и по времени суток (день / ночь).
 */
public final class NpcVisibilityRule {

    public static final int TIME_ALWAYS = 0;
    public static final int TIME_DAY = 1;
    public static final int TIME_NIGHT = 2;

    /** Начало ночи в сутках Minecraft (13000..23999 — ночь, 0..12999 — день). */
    public static final long NIGHT_START_TICK = 13000L;
    public static final long DAY_LENGTH_TICKS = 24000L;

    public static final NpcVisibilityRule ALWAYS = new NpcVisibilityRule("", "", TIME_ALWAYS);

    private final String requiredFlag;
    private final String forbiddenFlag;
    private final int timeWindow;

    public NpcVisibilityRule(String requiredFlag, String forbiddenFlag, int timeWindow) {
        this.requiredFlag = norm(requiredFlag);
        this.forbiddenFlag = norm(forbiddenFlag);
        this.timeWindow = Math.max(TIME_ALWAYS, Math.min(TIME_NIGHT, timeWindow));
    }

    public String getRequiredFlag() {
        return requiredFlag;
    }

    public String getForbiddenFlag() {
        return forbiddenFlag;
    }

    public int getTimeWindow() {
        return timeWindow;
    }

    public boolean isDefaultAlways() {
        return requiredFlag.isEmpty() && forbiddenFlag.isEmpty() && timeWindow == TIME_ALWAYS;
    }

    /** Проверяет, должен ли NPC быть виден и доступен игроку с заданными флагами в текущее время суток. */
    public boolean isVisibleFor(Set<String> playerFlags, long worldTime) {
        if (!requiredFlag.isEmpty() && (playerFlags == null || !playerFlags.contains(requiredFlag))) {
            return false;
        }
        if (!forbiddenFlag.isEmpty() && playerFlags != null && playerFlags.contains(forbiddenFlag)) {
            return false;
        }
        if (timeWindow != TIME_ALWAYS) {
            long tod = ((worldTime % DAY_LENGTH_TICKS) + DAY_LENGTH_TICKS) % DAY_LENGTH_TICKS;
            boolean isNight = tod >= NIGHT_START_TICK;
            if (timeWindow == TIME_DAY && isNight) {
                return false;
            }
            if (timeWindow == TIME_NIGHT && !isNight) {
                return false;
            }
        }
        return true;
    }

    public static String timeWindowLabelRu(int timeWindow) {
        switch (timeWindow) {
            case TIME_DAY:
                return "Только днём";
            case TIME_NIGHT:
                return "Только ночью";
            case TIME_ALWAYS:
            default:
                return "Всегда";
        }
    }

    private static String norm(String raw) {
        if (raw == null) {
            return "";
        }
        String t = raw.trim();
        return t.length() > 64 ? t.substring(0, 64) : t;
    }
}
