package ru.despitechernobyl.mc.client.anomaly;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Общие часы внешнего вида аномалий (всё, что движется по времени: разогрев, вспышки, угольки, мерцание). Обычно это просто {@code System.nanoTime()}.
 * Для проверок без экрана время можно замедлить параметром запуска {@code -Ddespitechernobyl.anomalyClockScale=0.25}: тогда вспышка длиной
 * полторы секунды растягивается на шесть, и при двух-трёх кадрах в секунду её можно рассмотреть по кадрам. На игру это не влияет (по умолчанию 1).
 */
@SideOnly(Side.CLIENT)
final class AnomalyClock {

    private static final double SCALE = readScale();

    private AnomalyClock() {
    }

    private static double readScale() {
        try {
            double v = Double.parseDouble(System.getProperty("despitechernobyl.anomalyClockScale", "1"));
            return v > 0.0 && v <= 10.0 ? v : 1.0;
        } catch (NumberFormatException e) {
            return 1.0;
        }
    }

    /** Время в наносекундах (с учётом замедления для проверок). */
    static long nanoTime() {
        return SCALE == 1.0 ? System.nanoTime() : (long) (System.nanoTime() * SCALE);
    }
}
