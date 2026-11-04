package ru.despitechernobyl.core.artifact;

import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Свойства, которые может давать артефакт. Значение у артефакта это число с плюсом или минусом, у «хорошего» свойства плюс полезен, а у
 * «вредного» ({@link #BLEED_CHANCE}) полезен минус. {@link #scale} это «одна единица ценности» свойства: по ней считается редкость артефакта
 * ({@link ArtifactRarity}); например 100 рейтинга защиты закрывают целый уровень опасности, это одно очко.
 * Это правила (ядро): без Minecraft.
 */
public enum ArtifactStat {
    /** Переносимый вес, кг. */
    CAPACITY("capacity", 10.0, false),
    /** Запас выносливости. */
    STAMINA("stamina", 20.0, false),
    /** Скорость ходьбы и бега, проценты. */
    SPEED("speed", 10.0, false),
    /** Пулестойкость, проценты. */
    BULLET_RESIST("bulletResist", 15.0, false),
    /** Защита от радиации, рейтинг. */
    PROTECTION_RADIATION("protRadiation", 100.0, false),
    PROTECTION_CHEMICAL("protChemical", 100.0, false),
    PROTECTION_PSIONIC("protPsionic", 100.0, false),
    PROTECTION_THERMAL("protThermal", 100.0, false),
    PROTECTION_ELECTRIC("protElectric", 100.0, false),
    /** Регенерация, здоровья в секунду (2 это одно сердечко). */
    REGEN("regen", 0.5, false),
    /** Вывод радиации: на сколько снижается доза за секунду (организм сам выводит около 0.03 в секунду). */
    RADIATION_REMOVAL("radiationRemoval", 0.3, false),
    /** Запас здоровья, единицы (2 это одно сердечко). */
    MAX_HEALTH("maxHealth", 4.0, false),
    /** Шанс кровотечения от удара, проценты (вредное: чем больше, тем хуже). Действует, когда в игре появится кровотечение. */
    BLEED_CHANCE("bleedChance", 20.0, true),
    /** Защита от разрыва, проценты: меньше урона от ударов мобов (когти, зубы, как «разрыв» в S.T.A.L.K.E.R.). */
    RUPTURE_RESIST("ruptureResist", 15.0, false),
    /**
     * Радиация артефакта (вредное): сам артефакт «фонит». Число в условных единицах, как в подсказке («Радиация: +5»); одна единица это
     * {@link ArtifactBuild#RADIATION_UNIT} дозы в секунду. Организм сам выводит около 0.02 дозы в секунду.
     */
    RADIATION("radiation", 10.0, true);

    private final String key;
    private final double scale;
    private final boolean harmfulWhenPositive;

    ArtifactStat(String key, double scale, boolean harmfulWhenPositive) {
        this.key = key;
        this.scale = scale;
        this.harmfulWhenPositive = harmfulWhenPositive;
    }

    /** Имя в artifacts.json. */
    public String getKey() {
        return key;
    }

    /** «Одна единица ценности» свойства. */
    public double getScale() {
        return scale;
    }

    /** Вредное ли свойство при положительном значении (шанс кровотечения). */
    public boolean isHarmfulWhenPositive() {
        return harmfulWhenPositive;
    }

    /** Польза свойства в «единицах ценности»: плюс у хорошего свойства и минус у вредного это польза, обратное это вред. */
    public double benefit(double value) {
        return (harmfulWhenPositive ? -value : value) / scale;
    }

    /** Свойство «защита» от опасности {@code type}. */
    public static ArtifactStat protection(HazardType type) {
        switch (type) {
            case RADIATION:
                return PROTECTION_RADIATION;
            case CHEMICAL:
                return PROTECTION_CHEMICAL;
            case PSIONIC:
                return PROTECTION_PSIONIC;
            case THERMAL:
                return PROTECTION_THERMAL;
            case ELECTRIC:
                return PROTECTION_ELECTRIC;
            default:
                throw new IllegalArgumentException("unknown hazard: " + type);
        }
    }

    /** Свойство по имени из artifacts.json или null. */
    public static ArtifactStat byKey(String key) {
        for (ArtifactStat stat : values()) {
            if (stat.key.equals(key)) {
                return stat;
            }
        }
        return null;
    }
}
