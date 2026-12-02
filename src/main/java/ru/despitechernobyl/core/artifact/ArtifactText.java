package ru.despitechernobyl.core.artifact;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Тексты свойств артефакта для подсказки, команд и (позже) окна осмотра: «Скорость: +8%», «Шанс кровотечения: +25%». Язык русский или
 * английский по выбору вызывающего. Числа пишутся без хвостовых нулей и одинаково при любой локали компьютера.
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactText {

    /** Одна строка свойства: текст и полезно ли оно (зелёное) или вредно (красное). */
    public static final class Line {
        private final String text;
        private final boolean good;

        Line(String text, boolean good) {
            this.text = text;
            this.good = good;
        }

        public String getText() {
            return text;
        }

        public boolean isGood() {
            return good;
        }
    }

    private ArtifactText() {
    }

    /** Название свойства. */
    public static String label(ArtifactStat stat, boolean ru) {
        switch (stat) {
            case CAPACITY:
                return ru ? "Переносимый вес" : "Carry weight";
            case STAMINA:
                return ru ? "Выносливость" : "Stamina";
            case SPEED:
                return ru ? "Скорость" : "Speed";
            case BULLET_RESIST:
                return ru ? "Пулестойкость" : "Bullet resistance";
            case PROTECTION_RADIATION:
                return ru ? "Защита от радиации" : "Radiation protection";
            case PROTECTION_CHEMICAL:
                return ru ? "Защита от химии" : "Chemical protection";
            case PROTECTION_PSIONIC:
                return ru ? "Защита от пси-излучения" : "Psi protection";
            case PROTECTION_THERMAL:
                return ru ? "Защита от жара" : "Heat protection";
            case PROTECTION_ELECTRIC:
                return ru ? "Защита от электричества" : "Electric protection";
            case REGEN:
                return ru ? "Регенерация" : "Regeneration";
            case RADIATION_REMOVAL:
                return ru ? "Вывод радиации" : "Radiation removal";
            case MAX_HEALTH:
                return ru ? "Здоровье" : "Health";
            case BLEED_CHANCE:
                return ru ? "Шанс кровотечения" : "Bleeding chance";
            case RUPTURE_RESIST:
                return ru ? "Защита от разрыва" : "Rupture protection";
            case RADIATION:
                return ru ? "Радиация" : "Radiation";
            default:
                return stat.getKey();
        }
    }

    /** Значение с плюсом или минусом и единицей: «+8%», «-5 кг», «+0.15/с». */
    public static String value(ArtifactStat stat, double value, boolean ru) {
        String number = number(value);
        String sign = value > 0.0 ? "+" : "";
        switch (stat) {
            case CAPACITY:
                return sign + number + (ru ? " кг" : " kg");
            case SPEED:
            case BULLET_RESIST:
            case RUPTURE_RESIST:
            case BLEED_CHANCE:
                return sign + number + "%";
            case REGEN:
            case RADIATION_REMOVAL:
                return sign + number + (ru ? "/с" : "/s");
            default:
                return sign + number;
        }
    }

    /** Все свойства артефакта по порядку списка свойств (сначала полезные, потом вредные). */
    public static List<Line> lines(ArtifactSpec spec, boolean ru) {
        return lines(spec, 1.0, ru);
    }

    /** Все свойства артефакта с учётом масштаба (эффективности изученного или поломки до 0%). */
    public static List<Line> lines(ArtifactSpec spec, double scale, boolean ru) {
        double safeScale = Math.max(0.0, scale);
        List<Line> good = new ArrayList<>();
        List<Line> bad = new ArrayList<>();
        for (ArtifactStat stat : ArtifactStat.values()) {
            for (Map.Entry<ArtifactStat, Double> e : spec.getEffects().entrySet()) {
                if (e.getKey() != stat || e.getValue() == 0.0) {
                    continue;
                }
                double scaled = e.getValue() * safeScale;
                boolean isGood = stat.benefit(e.getValue()) > 0.0;
                Line line = new Line(label(stat, ru) + ": " + value(stat, scaled, ru), isGood);
                (isGood ? good : bad).add(line);
            }
        }
        good.addAll(bad);
        return good;
    }

    /** Число без хвостовых нулей: 150, 0.15, -2.5 (до двух знаков). */
    static String number(double value) {
        java.math.BigDecimal rounded = new java.math.BigDecimal(Double.toString(value)).setScale(2, java.math.RoundingMode.HALF_UP);
        if (rounded.signum() == 0) {
            return "0";
        }
        return rounded.stripTrailingZeros().toPlainString();
    }
}
