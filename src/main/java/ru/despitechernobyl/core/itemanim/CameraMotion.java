package ru.despitechernobyl.core.itemanim;

/**
 * Движение камеры из ролика: поворот камеры в её собственных осях от первого кадра ролика (кватернион x, y, z, w).
 * В Blender руки и предмет прикреплены к камере, поэтому при повороте камеры качается мир, а не руки. В игре так же:
 * этот поворот добавляется к виду игрока (только картинка, куда игрок целится, не меняется).
 * Это правила (ядро): без Minecraft.
 */
public final class CameraMotion {

    /** Угол в градусах и ось поворота (единичная). */
    public static final class AxisAngle {
        public final double degrees;
        public final double x;
        public final double y;
        public final double z;

        AxisAngle(double degrees, double x, double y, double z) {
            this.degrees = degrees;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /** Кватернион (x, y, z, w) из матрицы поворота по столбцам. */
    public static double[] quaternion(float[] m) {
        double m00 = m[0], m11 = m[5], m22 = m[10];
        double tr = m00 + m11 + m22;
        double x;
        double y;
        double z;
        double w;
        if (tr > 0) {
            double s = Math.sqrt(tr + 1.0) * 2;
            w = 0.25 * s;
            x = (m[6] - m[9]) / s;
            y = (m[8] - m[2]) / s;
            z = (m[1] - m[4]) / s;
        } else if (m00 > m11 && m00 > m22) {
            double s = Math.sqrt(1.0 + m00 - m11 - m22) * 2;
            w = (m[6] - m[9]) / s;
            x = 0.25 * s;
            y = (m[4] + m[1]) / s;
            z = (m[8] + m[2]) / s;
        } else if (m11 > m22) {
            double s = Math.sqrt(1.0 + m11 - m00 - m22) * 2;
            w = (m[8] - m[2]) / s;
            x = (m[4] + m[1]) / s;
            y = 0.25 * s;
            z = (m[9] + m[6]) / s;
        } else {
            double s = Math.sqrt(1.0 + m22 - m00 - m11) * 2;
            w = (m[1] - m[4]) / s;
            x = (m[8] + m[2]) / s;
            y = (m[9] + m[6]) / s;
            z = 0.25 * s;
        }
        return new double[] {x, y, z, w};
    }

    private CameraMotion() {
    }

    /**
     * Поворот, который надо применить к миру (обратный повороту камеры), с множителем силы {@code strength}
     * (1 как в ролике, 0 выключено). Для поворота меньше сотой доли градуса возвращает нулевой угол.
     */
    public static AxisAngle worldRotation(double qx, double qy, double qz, double qw, double strength) {
        double len = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
        if (len < 1e-12 || strength == 0.0) {
            return new AxisAngle(0.0, 0.0, 1.0, 0.0);
        }
        qx /= len;
        qy /= len;
        qz /= len;
        qw /= len;
        if (qw < 0) { // кратчайший путь
            qx = -qx;
            qy = -qy;
            qz = -qz;
            qw = -qw;
        }
        double sin = Math.sqrt(qx * qx + qy * qy + qz * qz);
        double angle = 2.0 * Math.atan2(sin, qw);
        if (sin < 1e-9 || Math.toDegrees(angle) < 0.01) {
            return new AxisAngle(0.0, 0.0, 1.0, 0.0);
        }
        // мир поворачивается обратно камере
        return new AxisAngle(-Math.toDegrees(angle) * strength, qx / sin, qy / sin, qz / sin);
    }
}
