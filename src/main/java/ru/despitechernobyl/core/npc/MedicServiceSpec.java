package ru.despitechernobyl.core.npc;

/**
 * Настройки услуги медика в диалоге NPC (без зависимостей от Minecraft).
 */
public final class MedicServiceSpec {

    public static final MedicServiceSpec DISABLED = new MedicServiceSpec(false, 0L, true, true, true, true, true);

    private final boolean enabled;
    private final long price;
    private final boolean healHealth;
    private final boolean clearRadiation;
    private final boolean clearToxic;
    private final boolean clearPsi;
    private final boolean clearThermal;

    public MedicServiceSpec(boolean enabled, long price, boolean healHealth,
                            boolean clearRadiation, boolean clearToxic,
                            boolean clearPsi, boolean clearThermal) {
        this.enabled = enabled;
        this.price = Math.max(0L, price);
        this.healHealth = healHealth;
        this.clearRadiation = clearRadiation;
        this.clearToxic = clearToxic;
        this.clearPsi = clearPsi;
        this.clearThermal = clearThermal;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public long getPrice() {
        return price;
    }

    public boolean isHealHealth() {
        return healHealth;
    }

    public boolean isClearRadiation() {
        return clearRadiation;
    }

    public boolean isClearToxic() {
        return clearToxic;
    }

    public boolean isClearPsi() {
        return clearPsi;
    }

    public boolean isClearThermal() {
        return clearThermal;
    }
}
