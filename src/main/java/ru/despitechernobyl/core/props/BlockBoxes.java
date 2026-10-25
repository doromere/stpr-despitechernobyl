package ru.despitechernobyl.core.props;

/**
 * Повороты коробок для блоков, которые стоят лицом в одну из четырёх сторон (blockstate поворачивает модель на 0, 90, 180 или 270 градусов
 * вокруг центра блока). Нужны, чтобы столкновения и выделение поворачивались вместе с моделью. Чистые правила без Minecraft.
 */
public final class BlockBoxes {

    private BlockBoxes() {
    }

    /**
     * Поворачивает коробку {@code {x0, y0, z0, x1, y1, z1}} (в долях блока, вокруг центра 0.5, 0.5) на {@code quarterTurns} четвертей оборота
     * по часовой стрелке, если смотреть сверху (ось +X переходит в +Z): так вращает модель blockstate с «y: 90».
     */
    public static double[] rotateY(double[] box, int quarterTurns) {
        int k = ((quarterTurns % 4) + 4) % 4;
        double[] r = box.clone();
        for (int i = 0; i < k; i++) {
            double x0 = r[0] - 0.5;
            double x1 = r[3] - 0.5;
            double z0 = r[2] - 0.5;
            double z1 = r[5] - 0.5;
            // (x, z) -> (-z, x)
            r = new double[] {-z1 + 0.5, r[1], x0 + 0.5, -z0 + 0.5, r[4], x1 + 0.5};
        }
        return r;
    }

    /** На сколько клеток по X и Z сдвинута вторая половина двойного блока при повороте {@code quarterTurns} (без поворота это +X). */
    public static int[] partOffset(int quarterTurns) {
        int k = ((quarterTurns % 4) + 4) % 4;
        switch (k) {
            case 0:
                return new int[] {1, 0};
            case 1:
                return new int[] {0, 1};
            case 2:
                return new int[] {-1, 0};
            default:
                return new int[] {0, -1};
        }
    }
}
