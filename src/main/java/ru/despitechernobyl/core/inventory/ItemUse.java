package ru.despitechernobyl.core.inventory;

import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.core.radiation.RadiationState;

/**
 * Применение предмета (антирад, бинт, аптечка, еда): правила «можно ли» и «что произойдёт», плюс таймер, который отсчитывает время применения.
 * Это правила (ядро): без Minecraft. Время применения берётся из {@link ItemSpec#getUseSeconds()}: когда будет анимация,
 * её длина должна совпасть с этим числом (items.json, поле useSeconds).
 */
public final class ItemUse {

    private final ItemSpec spec;
    private double elapsed;

    public ItemUse(ItemSpec spec) {
        this.spec = spec;
    }

    /**
     * Можно ли начать применение: предмет применяемый и хотя бы один его эффект сейчас нужен (есть доза, которую снимать, не хватает
     * здоровья, не полная сытость). Так бинт не тратится при полном здоровье.
     */
    public static boolean canStart(ItemSpec spec, PlayerNeeds needs) {
        UseProfile use = spec.getUse();
        return (use.getRadiationCure() > 0.0 && needs.getDose() > 0.0)
                || (use.getToxicCure() > 0.0 && needs.getToxicDose() > 0.0)
                || (use.getPsiCure() > 0.0 && needs.getPsiDose() > 0.0)
                || (use.getThermalCure() > 0.0 && needs.getThermalDose() > 0.0)
                || (use.getBleedCure() > 0.0 && needs.isBleeding())
                || (use.getHeal() > 0.0 && needs.missingHealth() > 1.0e-6)
                || (use.getFoodHunger() > 0.0 && needs.isHungry());
    }

    public ItemSpec getSpec() {
        return spec;
    }

    /** Проходит время. true, когда применение закончилось (вызывающий должен применить эффект ровно один раз). */
    public boolean advance(double seconds) {
        if (seconds > 0.0) {
            elapsed += seconds;
        }
        return elapsed >= spec.getUseSeconds();
    }

    /** Доля выполненного 0..1 (для полоски на экране). */
    public double progress() {
        double total = spec.getUseSeconds();
        return total <= 0.0 ? 1.0 : Math.min(1.0, elapsed / total);
    }

    /** Применяет пси-блокатор к дозе пси-излучения. Возвращает, на сколько реально снизилась доза. */
    public static double applyPsiEffect(ItemSpec spec, RadiationState psi) {
        return psi.cure(spec.getPsiCure());
    }

    /** Применяет охлаждающий гель к дозе термического заражения. Возвращает, на сколько реально снизилась доза. */
    public static double applyThermalEffect(ItemSpec spec, RadiationState thermal) {
        return thermal.cure(spec.getThermalCure());
    }

    /** Применяет антидот к дозе отравления химией. Возвращает, на сколько реально снизилась доза. */
    public static double applyToxicEffect(ItemSpec spec, RadiationState toxic) {
        return toxic.cure(spec.getToxicCure());
    }

    /** Применяет эффект предмета к радиации игрока. Возвращает, на сколько реально снизилась доза. */
    public static double applyEffect(ItemSpec spec, RadiationState radiation) {
        return radiation.cure(spec.getRadiationCure());
    }

    /** Применяет бинт или аптечку к кровотечению игрока. Возвращает, на сколько процентов реально снизилась кровь. */
    public static double applyBleedingEffect(ItemSpec spec, BleedingState bleeding) {
        return bleeding.cure(spec.getBleedCure());
    }
}
