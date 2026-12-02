package ru.despitechernobyl.core.artifact;

import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.EquipmentLoadout;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Износ прочности изученных артефактов на поясе в зависимости от выполняемых задач.
 * Неизученные артефакты и пассивные слоты при простое не изнашиваются;
 * тратится прочность только у тех надетых изученных артефактов, чьё свойство сейчас задействовано.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactWear {

    /** Базовый износ за 1 секунду активной защиты от зоны (рад/токс/пси/терм). (~138 мин непрерывной работы). */
    public static final float HAZARD_ZONE_PER_SECOND = 0.012F;
    /** Базовый износ за 1 секунду активного вывода накопленной радиации. */
    public static final float RAD_REMOVAL_PER_SECOND = 0.010F;
    /** Базовый износ за 1 секунду активной регенерации здоровья. */
    public static final float REGEN_PER_SECOND = 0.010F;
    /** Базовый износ за 1 секунду активной помощи с весом, скоростью или выносливостью. */
    public static final float MOBILITY_PER_SECOND = 0.008F;
    /** Базовый износ за 1 секунду удержания бонуса максимального здоровья. */
    public static final float MAX_HEALTH_PER_SECOND = 0.003F;
    /** Износ за одно срабатывание защиты при попадании одиночного разряда аномалии (Электра). */
    public static final float ANOMALY_HIT_WEAR = 0.15F;
    /** Износ за один тик частой аномалии каждые 5 тиков (Жарка, Жгучий пух, Пар: ~0.06%/с). */
    public static final float ANOMALY_PULSE_FAST = 0.015F;
    /** Износ за один тик аномалии каждые 10 тиков (Плазма, Кисель: ~0.05%/с). */
    public static final float ANOMALY_PULSE_HALF = 0.025F;
    /** Износ за одно попадание пули или удара разрыва. */
    public static final float COMBAT_HIT_WEAR = 0.12F;

    private ArtifactWear() {
    }

    /** Какому свойству артефакта соответствует защита от данного типа угрозы. */
    public static ArtifactStat protectionStat(HazardType type) {
        if (type == null) {
            return null;
        }
        switch (type) {
            case RADIATION:
                return ArtifactStat.PROTECTION_RADIATION;
            case PSIONIC:
                return ArtifactStat.PROTECTION_PSIONIC;
            case THERMAL:
                return ArtifactStat.PROTECTION_THERMAL;
            case CHEMICAL:
                return ArtifactStat.PROTECTION_CHEMICAL;
            case ELECTRIC:
                return ArtifactStat.PROTECTION_ELECTRIC;
            default:
                return null;
        }
    }

    /**
     * Списывает прочность изученных артефактов, защищающих от угрозы {@code hazard}.
     * Возвращает true, если хотя бы у одного артефакта сменился целый процент или он сломался (пора синхронизировать).
     */
    public static boolean wearForHazard(PlayerInventory inv, HazardType hazard, float amount) {
        ArtifactStat stat = protectionStat(hazard);
        return stat != null && wearForStat(inv, stat, amount);
    }

    /**
     * Списывает {@code amount} прочности со всех активных изученных артефактов, выполняющих задачу {@code stat}
     * (чей вклад по {@link ArtifactStat#benefit(double)} положителен и состояние &gt; 0%).
     * Возвращает true, если изменился отображаемый целый процент или артефакт достиг 0%.
     */
    public static boolean wearForStat(PlayerInventory inv, ArtifactStat stat, float amount) {
        return inv != null && wearForStat(inv.getLoadout(), stat, amount);
    }

    /** То же напрямую по экипировке (удобно для модульных тестов). */
    public static boolean wearForStat(EquipmentLoadout loadout, ArtifactStat stat, float amount) {
        if (loadout == null || stat == null || amount <= 0.0F) {
            return false;
        }
        int active = loadout.activeArtifactSlots();
        if (active <= 0) {
            return false;
        }
        ArtifactCatalog catalog = ArtifactCatalog.current();
        boolean syncNeeded = false;
        for (int i = 0; i < active; i++) {
            ItemSpec spec = loadout.get(SlotKind.ARTIFACT, i);
            if (spec == null) {
                continue;
            }
            ItemState state = loadout.getState(SlotKind.ARTIFACT, i);
            if (!state.isStudied() || Condition.isBroken(state.getCondition())) {
                continue;
            }
            ArtifactSpec artifact = catalog.get(spec.getId());
            if (artifact == null || stat.benefit(artifact.get(stat)) <= 0.0) {
                continue;
            }
            float before = state.getCondition();
            float after = Condition.clamp(before - amount);
            if (after != before) {
                loadout.setState(SlotKind.ARTIFACT, i, state.withCondition(after));
                if ((int) before != (int) after || after <= 0.0F) {
                    syncNeeded = true;
                }
            }
        }
        return syncNeeded;
    }
}
