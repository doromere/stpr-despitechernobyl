package ru.despitechernobyl.core.artifact;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Сборка: сумма свойств всех артефактов в контейнере. Из неё игра берёт вес, выносливость, скорость и т.д.
 * Крайние значения ограничены, чтобы сборка не ломала игру (скорость не меньше 60% и не больше 130% обычной, пулестойкость до 90% вместе с бронёй считает
 * экипировка, шанс кровотечения 0..100%).
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactBuild {

    public static final ArtifactBuild EMPTY = new ArtifactBuild(new EnumMap<ArtifactStat, Double>(ArtifactStat.class));

    public static final double MIN_SPEED = 0.6;
    public static final double MAX_SPEED = 1.3;
    /** Предел защиты от разрыва от артефактов, проценты. */
    public static final double MAX_RUPTURE_RESIST = 90.0;
    /** Сколько дозы радиации в секунду даёт одна единица свойства «радиация» (5 единиц это 0.025 дозы в секунду, чуть больше естественного вывода). */
    public static final double RADIATION_UNIT = 0.005;

    private final Map<ArtifactStat, Double> totals;

    private ArtifactBuild(Map<ArtifactStat, Double> totals) {
        this.totals = totals;
    }

    /** Артефакт в ячейке вместе с коэффициентом его эффективности и состояния (из {@link ItemState#artifactScale()}). */
    public static final class Entry {
        private final ArtifactSpec spec;
        private final double scale;

        public Entry(ArtifactSpec spec, ItemState state) {
            this(spec, state == null ? 1.0 : state.artifactScale());
        }

        public Entry(ArtifactSpec spec, double scale) {
            this.spec = spec;
            this.scale = Math.max(0.0, scale);
        }

        public ArtifactSpec getSpec() {
            return spec;
        }

        public double getScale() {
            return scale;
        }
    }

    public static ArtifactBuild of(Collection<ArtifactSpec> worn) {
        EnumMap<ArtifactStat, Double> sum = new EnumMap<>(ArtifactStat.class);
        for (ArtifactSpec spec : worn) {
            if (spec == null) {
                continue;
            }
            for (Map.Entry<ArtifactStat, Double> e : spec.getEffects().entrySet()) {
                sum.merge(e.getKey(), e.getValue(), Double::sum);
            }
        }
        return new ArtifactBuild(sum);
    }

    /** Собирает свойства с учётом эффективности изученных артефактов и поломки до 0%. */
    public static ArtifactBuild ofEntries(Collection<Entry> worn) {
        if (worn == null || worn.isEmpty()) {
            return EMPTY;
        }
        EnumMap<ArtifactStat, Double> sum = new EnumMap<>(ArtifactStat.class);
        for (Entry entry : worn) {
            if (entry == null || entry.spec == null || entry.scale <= 0.0) {
                continue;
            }
            for (Map.Entry<ArtifactStat, Double> e : entry.spec.getEffects().entrySet()) {
                sum.merge(e.getKey(), e.getValue() * entry.scale, Double::sum);
            }
        }
        return new ArtifactBuild(sum);
    }

    /** Сумма свойства по всем артефактам (с плюсом или минусом). */
    public double get(ArtifactStat stat) {
        Double v = totals.get(stat);
        return v == null ? 0.0 : v;
    }

    public boolean isEmpty() {
        return totals.isEmpty();
    }

    /** Прибавка к переносимому весу, кг (может быть отрицательной). */
    public double capacityBonus() {
        return get(ArtifactStat.CAPACITY);
    }

    /** Прибавка к выносливости (может быть отрицательной). */
    public double staminaBonus() {
        return get(ArtifactStat.STAMINA);
    }

    /** Множитель скорости: 1 без артефактов, не меньше {@link #MIN_SPEED} и не больше {@link #MAX_SPEED}. */
    public double speedMultiplier() {
        return Math.max(MIN_SPEED, Math.min(MAX_SPEED, 1.0 + get(ArtifactStat.SPEED) / 100.0));
    }

    /** Пулестойкость артефактов в процентах (сумма, без потолка: потолок общий у всей экипировки). */
    public double bulletResist() {
        return get(ArtifactStat.BULLET_RESIST);
    }

    /** Рейтинг защиты от опасности (может быть отрицательным: тогда артефакт ослабляет защиту). */
    public double protection(HazardType type) {
        return get(ArtifactStat.protection(type));
    }

    /** Здоровье в секунду (не меньше нуля). */
    public double regenPerSecond() {
        return Math.max(0.0, get(ArtifactStat.REGEN));
    }

    /** Снижение дозы радиации в секунду (не меньше нуля). */
    public double radiationRemovalPerSecond() {
        return Math.max(0.0, get(ArtifactStat.RADIATION_REMOVAL));
    }

    /** Защита от разрыва от артефактов, 0..{@link #MAX_RUPTURE_RESIST} процентов. */
    public double ruptureResist() {
        return Math.max(0.0, Math.min(MAX_RUPTURE_RESIST, get(ArtifactStat.RUPTURE_RESIST)));
    }

    /** Сколько дозы радиации в секунду «фонят» сами артефакты (не меньше нуля; защита от радиации на это не действует). */
    public double radiationPerSecond() {
        return Math.max(0.0, get(ArtifactStat.RADIATION)) * RADIATION_UNIT;
    }

    /** Прибавка к запасу здоровья (может быть отрицательной). */
    public double maxHealthBonus() {
        return get(ArtifactStat.MAX_HEALTH);
    }

    /** Шанс кровотечения от удара, 0..100 процентов. */
    public double bleedChance() {
        return Math.max(0.0, Math.min(100.0, get(ArtifactStat.BLEED_CHANCE)));
    }
}
