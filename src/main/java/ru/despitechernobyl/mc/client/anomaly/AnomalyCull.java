package ru.despitechernobyl.mc.client.anomaly;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Проверка «виден ли шар на экране»: если аномалия целиком за спиной или сбоку от камеры, строить её вершины незачем (в кадре её всё равно нет).
 * Берём шесть плоскостей усечённой пирамиды видимости из матрицы проекции и проверяем, не лежит ли шар целиком по ту сторону какой-нибудь из них.
 * Проверка с запасом (шар считается видимым, если есть хоть малейшие сомнения), поэтому картинка не меняется.
 */
@SideOnly(Side.CLIENT)
final class AnomalyCull {

    private AnomalyCull() {
    }

    /**
     * @param mv видовая матрица (как её отдаёт OpenGL, по столбцам), в которой нет сдвига на положение камеры
     * @param pr матрица проекции
     * @param px положение ног наблюдателя: вершины мира считаются относительно него (так же, как в {@link AnomalyLightPost#fillCenter})
     * @param cx центр шара в мире
     * @param radius радиус шара (с запасом на всё, что аномалия рисует вокруг центра)
     */
    static boolean sphereVisible(float[] mv, float[] pr, double px, double py, double pz, double cx, double cy, double cz, double radius) {
        double dx = cx - px;
        double dy = cy - py;
        double dz = cz - pz;
        double ex = mv[0] * dx + mv[4] * dy + mv[8] * dz + mv[12];
        double ey = mv[1] * dx + mv[5] * dy + mv[9] * dz + mv[13];
        double ez = mv[2] * dx + mv[6] * dy + mv[10] * dz + mv[14];
        // строки матрицы проекции: row r = (pr[r], pr[4 + r], pr[8 + r], pr[12 + r])
        for (int plane = 0; plane < 5; plane++) {
            double a;
            double b;
            double c;
            double d;
            switch (plane) {
                case 0: // левая: w + x
                    a = pr[3] + pr[0];
                    b = pr[7] + pr[4];
                    c = pr[11] + pr[8];
                    d = pr[15] + pr[12];
                    break;
                case 1: // правая: w - x
                    a = pr[3] - pr[0];
                    b = pr[7] - pr[4];
                    c = pr[11] - pr[8];
                    d = pr[15] - pr[12];
                    break;
                case 2: // нижняя: w + y
                    a = pr[3] + pr[1];
                    b = pr[7] + pr[5];
                    c = pr[11] + pr[9];
                    d = pr[15] + pr[13];
                    break;
                case 3: // верхняя: w - y
                    a = pr[3] - pr[1];
                    b = pr[7] - pr[5];
                    c = pr[11] - pr[9];
                    d = pr[15] - pr[13];
                    break;
                default: // ближняя: w + z
                    a = pr[3] + pr[2];
                    b = pr[7] + pr[6];
                    c = pr[11] + pr[10];
                    d = pr[15] + pr[14];
                    break;
            }
            double len = Math.sqrt(a * a + b * b + c * c);
            if (len < 1.0e-9) {
                continue;
            }
            if ((a * ex + b * ey + c * ez + d) / len < -radius) {
                return false;
            }
        }
        return true;
    }
}
