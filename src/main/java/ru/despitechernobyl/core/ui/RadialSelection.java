package ru.despitechernobyl.core.ui;

/**
 * Какой сектор кругового меню выбран по положению курсора. Нулевой сектор смотрит вверх, дальше по часовой стрелке.
 * Это правила (ядро): без Minecraft.
 */
public final class RadialSelection {

    private RadialSelection() {
    }

    /**
     * @param dx смещение курсора от центра вправо (экранные координаты)
     * @param dy смещение курсора от центра вниз
     * @param sectors сколько секторов в круге
     * @param deadZone радиус центральной «мёртвой» зоны: внутри ничего не выбрано
     * @return номер сектора 0..sectors-1 или -1, если курсор в центре
     */
    public static int sectorAt(double dx, double dy, int sectors, double deadZone) {
        if (sectors < 1 || Math.hypot(dx, dy) < deadZone) {
            return -1;
        }
        double angle = Math.atan2(dx, -dy); // 0 вверх, растёт по часовой
        if (angle < 0) {
            angle += Math.PI * 2.0;
        }
        double width = Math.PI * 2.0 / sectors;
        // сектор 0 расположен симметрично вокруг направления «вверх»
        int index = (int) Math.floor((angle + width / 2.0) / width) % sectors;
        return index;
    }

    /** Направление к центру сектора в радианах (0 вверх, по часовой): куда рисовать значок. */
    public static double centerAngle(int index, int sectors) {
        return index * Math.PI * 2.0 / sectors;
    }
}
