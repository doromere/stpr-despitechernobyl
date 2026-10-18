package ru.despitechernobyl.core.inventory;

/**
 * Что делает предмет, когда его применяют (антирад, бинт, аптечка, еда): сколько снимает дозы радиации, сколько здоровья
 * восстанавливает, сколько сытости добавляет и сколько секунд длится применение. Нули означают «этого эффекта нет».
 * Неизменяемый класс. Это правила (ядро): без Minecraft.
 */
public final class UseProfile {

    public static final UseProfile NONE = new UseProfile(0.0, 0.0, 0.0, 0.0, 0.0);

    private final double radiationCure;
    private final double heal;
    private final double foodHunger;
    private final double foodSaturation;
    private final double seconds;

    /**
     * @param radiationCure на сколько единиц дозы снижается радиация (из 100)
     * @param heal сколько здоровья восстанавливается (в единицах Minecraft: 2 это одно сердечко, всего 20)
     * @param foodHunger сколько единиц сытости добавляется (всего 20)
     * @param foodSaturation насыщение (как у еды в Minecraft)
     * @param seconds сколько секунд длится применение
     */
    public UseProfile(double radiationCure, double heal, double foodHunger, double foodSaturation, double seconds) {
        for (double v : new double[] {radiationCure, heal, foodHunger, foodSaturation, seconds}) {
            if (v < 0 || Double.isNaN(v) || Double.isInfinite(v)) {
                throw new IllegalArgumentException("bad use values");
            }
        }
        this.radiationCure = radiationCure;
        this.heal = heal;
        this.foodHunger = foodHunger;
        this.foodSaturation = foodSaturation;
        this.seconds = seconds;
    }

    public double getRadiationCure() {
        return radiationCure;
    }

    public double getHeal() {
        return heal;
    }

    public double getFoodHunger() {
        return foodHunger;
    }

    public double getFoodSaturation() {
        return foodSaturation;
    }

    public double getSeconds() {
        return seconds;
    }

    /** Есть ли хоть один эффект: предмет можно применить. */
    public boolean hasEffect() {
        return radiationCure > 0.0 || heal > 0.0 || foodHunger > 0.0;
    }
}
