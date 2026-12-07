package ru.despitechernobyl.core.inventory;

/**
 * Что делает предмет, когда его применяют (антирад, бинт, аптечка, еда): сколько снимает дозы радиации, сколько здоровья
 * восстанавливает, сколько сытости добавляет и сколько секунд длится применение. Нули означают «этого эффекта нет».
 * Неизменяемый класс. Это правила (ядро): без Minecraft.
 */
public final class UseProfile {

    public static final UseProfile NONE = new UseProfile(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);

    private final double radiationCure;
    private final double toxicCure;
    private final double psiCure;
    private final double thermalCure;
    private final double bleedCure;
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
        this(radiationCure, heal, foodHunger, foodSaturation, seconds, 0.0);
    }

    /** То же и {@code toxicCure}: на сколько единиц дозы снижается отравление химией (антидот). */
    public UseProfile(double radiationCure, double heal, double foodHunger, double foodSaturation, double seconds, double toxicCure) {
        this(radiationCure, heal, foodHunger, foodSaturation, seconds, toxicCure, 0.0);
    }

    /** То же и {@code psiCure}: на сколько единиц дозы снижается пси-излучение (пси-блокатор). */
    public UseProfile(double radiationCure, double heal, double foodHunger, double foodSaturation, double seconds, double toxicCure,
                      double psiCure) {
        this(radiationCure, heal, foodHunger, foodSaturation, seconds, toxicCure, psiCure, 0.0);
    }

    /** То же и {@code thermalCure}: на сколько единиц дозы снижается термическое заражение, перегрев (охлаждающий гель). */
    public UseProfile(double radiationCure, double heal, double foodHunger, double foodSaturation, double seconds, double toxicCure,
                      double psiCure, double thermalCure) {
        this(radiationCure, heal, foodHunger, foodSaturation, seconds, toxicCure, psiCure, thermalCure, 0.0);
    }

    /** То же и {@code bleedCure}: на сколько процентов (0..100) снижается кровотечение (бинт, аптечка). */
    public UseProfile(double radiationCure, double heal, double foodHunger, double foodSaturation, double seconds, double toxicCure,
                      double psiCure, double thermalCure, double bleedCure) {
        for (double v : new double[] {radiationCure, heal, foodHunger, foodSaturation, seconds, toxicCure, psiCure, thermalCure, bleedCure}) {
            if (v < 0 || Double.isNaN(v) || Double.isInfinite(v)) {
                throw new IllegalArgumentException("bad use values");
            }
        }
        this.radiationCure = radiationCure;
        this.toxicCure = toxicCure;
        this.psiCure = psiCure;
        this.thermalCure = thermalCure;
        this.bleedCure = bleedCure;
        this.heal = heal;
        this.foodHunger = foodHunger;
        this.foodSaturation = foodSaturation;
        this.seconds = seconds;
    }

    public double getRadiationCure() {
        return radiationCure;
    }

    public double getToxicCure() {
        return toxicCure;
    }

    public double getPsiCure() {
        return psiCure;
    }

    public double getThermalCure() {
        return thermalCure;
    }

    /** На сколько процентов (0..100) снижается кровотечение при одном применении. */
    public double getBleedCure() {
        return bleedCure;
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
        return radiationCure > 0.0 || toxicCure > 0.0 || psiCure > 0.0 || thermalCure > 0.0
                || bleedCure > 0.0 || heal > 0.0 || foodHunger > 0.0;
    }
}
