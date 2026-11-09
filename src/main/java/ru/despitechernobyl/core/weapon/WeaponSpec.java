package ru.despitechernobyl.core.weapon;

/**
 * Настройки одного оружия из weapons.json: предмет, темп стрельбы, перезарядка и обвесы.
 * Это правила (ядро): без Minecraft.
 */
public final class WeaponSpec {

    public final String id;
    /** Имя предмета в items.json, которым оружие надевается в слот. */
    public final String itemId;
    public final double rpm;
    public final boolean auto;
    /** Длительность перезарядки в секундах; 0: как в записи анимации. */
    public final double reloadSeconds;
    public final WeaponLayout layout;

    public WeaponSpec(String id, String itemId, double rpm, boolean auto, double reloadSeconds, WeaponLayout layout) {
        if (id == null || id.isEmpty() || itemId == null || itemId.isEmpty()) {
            throw new IllegalArgumentException("weapon needs id and item");
        }
        if (rpm <= 0) {
            throw new IllegalArgumentException("rpm must be positive");
        }
        this.id = id;
        this.itemId = itemId;
        this.rpm = rpm;
        this.auto = auto;
        this.reloadSeconds = Math.max(0, reloadSeconds);
        this.layout = layout;
    }
}
