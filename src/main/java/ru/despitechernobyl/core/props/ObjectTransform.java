package ru.despitechernobyl.core.props;

/**
 * Настройки отдельного объекта-модели в мире (ящик, бочка, диван): размер по трём осям, поворот в любой угол, наклон и смещение.
 * Их задаёт встроенный редактор, а рисование и столкновения берут отсюда одни и те же числа, поэтому картинка и коробка совпадают.
 *
 * Как применяется (порядок важен): модель стоит по центру блока, а точка вращения это центр её основания (x = 0.5, y = 0, z = 0.5).
 * Сначала размер, потом крен (вокруг оси Z), потом наклон (вокруг оси X), потом поворот (вокруг оси Y), потом смещение.
 * Положительный угол вращает против часовой стрелки, если смотреть со стороны положительного конца оси на начало координат
 * (так же, как в OpenGL). Все числа ограничиваются безопасными пределами.
 *
 * Неизменяемый класс. Это правила (ядро): без Minecraft.
 */
public final class ObjectTransform {

    public static final double MIN_SCALE = 0.1;
    public static final double MAX_SCALE = 4.0;
    public static final double MAX_OFFSET = 1.0;

    public static final ObjectTransform IDENTITY = new ObjectTransform(1, 1, 1, 0, 0, 0, 0, 0, 0);

    private final double scaleX;
    private final double scaleY;
    private final double scaleZ;
    private final double yaw;
    private final double pitch;
    private final double roll;
    private final double offsetX;
    private final double offsetY;
    private final double offsetZ;

    /**
     * @param yaw    поворот вокруг вертикали, градусы (любой угол; приводится к -180..180)
     * @param pitch  наклон вперёд-назад, градусы (-180..180)
     * @param roll   крен набок, градусы (-180..180)
     */
    public ObjectTransform(double scaleX, double scaleY, double scaleZ, double yaw, double pitch, double roll,
                           double offsetX, double offsetY, double offsetZ) {
        this.scaleX = clampScale(scaleX);
        this.scaleY = clampScale(scaleY);
        this.scaleZ = clampScale(scaleZ);
        this.yaw = wrapAngle(yaw);
        this.pitch = wrapAngle(pitch);
        this.roll = wrapAngle(roll);
        this.offsetX = clampOffset(offsetX);
        this.offsetY = clampOffset(offsetY);
        this.offsetZ = clampOffset(offsetZ);
    }

    private static double clampScale(double v) {
        return Double.isNaN(v) ? 1.0 : Math.max(MIN_SCALE, Math.min(MAX_SCALE, v));
    }

    private static double clampOffset(double v) {
        return Double.isNaN(v) ? 0.0 : Math.max(-MAX_OFFSET, Math.min(MAX_OFFSET, v));
    }

    /** Приводит угол к диапазону -180..180. */
    public static double wrapAngle(double degrees) {
        if (Double.isNaN(degrees) || Double.isInfinite(degrees)) {
            return 0.0;
        }
        double a = degrees % 360.0;
        if (a > 180.0) {
            a -= 360.0;
        } else if (a < -180.0) {
            a += 360.0;
        }
        return a;
    }

    /** Из девяти чисел в порядке {@link #toArray()}; лишнее или недостающее заменяется значениями по умолчанию. */
    public static ObjectTransform fromArray(double[] v) {
        double[] d = IDENTITY.toArray();
        if (v != null) {
            System.arraycopy(v, 0, d, 0, Math.min(v.length, d.length));
        }
        return new ObjectTransform(d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7], d[8]);
    }

    /** Порядок: размер x, y, z; поворот, наклон, крен; смещение x, y, z. */
    public double[] toArray() {
        return new double[] {scaleX, scaleY, scaleZ, yaw, pitch, roll, offsetX, offsetY, offsetZ};
    }

    public double getScaleX() {
        return scaleX;
    }

    public double getScaleY() {
        return scaleY;
    }

    public double getScaleZ() {
        return scaleZ;
    }

    public double getYaw() {
        return yaw;
    }

    public double getPitch() {
        return pitch;
    }

    public double getRoll() {
        return roll;
    }

    public double getOffsetX() {
        return offsetX;
    }

    public double getOffsetY() {
        return offsetY;
    }

    public double getOffsetZ() {
        return offsetZ;
    }

    /** Ничего не изменено (с точностью до тысячной): такой объект остаётся обычным быстрым блоком. */
    public boolean isIdentity() {
        double[] a = toArray();
        double[] b = IDENTITY.toArray();
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > 1.0e-3) {
                return false;
            }
        }
        return true;
    }

    /** Куда переходит точка {@code (x, y, z)} из координат внутри блока (0..1) после применения настроек. */
    public double[] apply(double x, double y, double z) {
        double px = (x - 0.5) * scaleX;
        double py = y * scaleY;
        double pz = (z - 0.5) * scaleZ;
        // крен вокруг Z
        double c = Math.cos(Math.toRadians(roll));
        double s = Math.sin(Math.toRadians(roll));
        double nx = px * c - py * s;
        double ny = px * s + py * c;
        px = nx;
        py = ny;
        // наклон вокруг X
        c = Math.cos(Math.toRadians(pitch));
        s = Math.sin(Math.toRadians(pitch));
        double ny2 = py * c - pz * s;
        double nz = py * s + pz * c;
        py = ny2;
        pz = nz;
        // поворот вокруг Y
        c = Math.cos(Math.toRadians(yaw));
        s = Math.sin(Math.toRadians(yaw));
        double nx2 = px * c + pz * s;
        double nz2 = -px * s + pz * c;
        return new double[] {nx2 + 0.5 + offsetX, py + offsetY, nz2 + 0.5 + offsetZ};
    }

    /**
     * Прямая коробка, в которую вписывается преобразованная коробка модели {@code box = {x0, y0, z0, x1, y1, z1}}, обрезанная границами
     * блока (Minecraft считает столкновения и выделение только внутри своего блока). Так получаются приблизительные, но безопасные границы.
     */
    public double[] boundsOf(double[] box) {
        double[] r = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i < 8; i++) {
            double[] p = apply((i & 1) == 0 ? box[0] : box[3], (i & 2) == 0 ? box[1] : box[4], (i & 4) == 0 ? box[2] : box[5]);
            for (int c = 0; c < 3; c++) {
                r[c] = Math.min(r[c], p[c]);
                r[c + 3] = Math.max(r[c + 3], p[c]);
            }
        }
        for (int c = 0; c < 3; c++) {
            r[c] = Math.max(0.0, Math.min(1.0, r[c]));
            r[c + 3] = Math.max(0.0, Math.min(1.0, r[c + 3]));
            if (r[c + 3] - r[c] < 0.05) { // совсем плоская коробка: делаем тонкую, чтобы по объекту можно было попасть
                double mid = (r[c] + r[c + 3]) / 2.0;
                double lo = Math.max(0.0, Math.min(1.0 - 0.05, mid - 0.025));
                r[c] = lo;
                r[c + 3] = lo + 0.05;
            }
        }
        return r;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ObjectTransform && java.util.Arrays.equals(toArray(), ((ObjectTransform) o).toArray());
    }

    @Override
    public int hashCode() {
        return java.util.Arrays.hashCode(toArray());
    }
}
