package ru.despitechernobyl.mc.client.hud;

/**
 * Клиентское состояние режима предпросмотра всего HUD (/dchud preview).
 * Не меняет реальные статы игрока — только заставляет все виджеты HUD рисовать демонстрационные данные,
 * чтобы можно было оценить выравнивание, контраст и масштаб всего HUD за один взгляд.
 */
public final class HudPreviewState {

    private static boolean active = false;
    private static boolean criticalDemo = false;

    private HudPreviewState() {
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isCriticalDemo() {
        return active && criticalDemo;
    }

    public static boolean toggle() {
        active = !active;
        if (!active) {
            criticalDemo = false;
        }
        return active;
    }

    public static void set(boolean enabled, boolean critical) {
        active = enabled;
        criticalDemo = enabled && critical;
    }
}
