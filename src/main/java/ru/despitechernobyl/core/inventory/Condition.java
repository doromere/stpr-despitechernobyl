package ru.despitechernobyl.core.inventory;

/**
 * Состояние предмета в процентах: 100 новый, 0 сломан. Есть только у предметов с {@link ItemSpec#isDurable()} (броня, позже оружие).
 * Сломанный предмет не исчезает: остаётся на 0% и ничего не даёт, пока его не починят. Это правила (ядро): без Minecraft.
 */
public final class Condition {

    public static final float MAX = 100.0F;

    private Condition() {
    }

    /** Приводит значение к диапазону 0..100 (мусор вроде NaN становится 100: лучше целый предмет, чем потерянный). */
    public static float clamp(float value) {
        if (Float.isNaN(value)) {
            return MAX;
        }
        return Math.max(0.0F, Math.min(MAX, value));
    }

    public static boolean isBroken(float condition) {
        return condition <= 0.0F;
    }

    /** Во сколько раз состояние уменьшает защиту и бонусы: пропорционально, 50% состояния это половина защиты, 0% нет защиты. */
    public static double effectiveness(float condition) {
        return (double) clamp(condition) / MAX;
    }

    /** Состояние после износа на {@code amount} процентов (не ниже 0). */
    public static float worn(float condition, double amount) {
        if (!(amount > 0.0)) {
            return clamp(condition);
        }
        return clamp((float) (condition - amount));
    }

    /** Состояние после починки на {@code amount} процентов (не выше 100). */
    public static float repaired(float condition, double amount) {
        if (!(amount > 0.0)) {
            return clamp(condition);
        }
        return clamp((float) (condition + amount));
    }
}
