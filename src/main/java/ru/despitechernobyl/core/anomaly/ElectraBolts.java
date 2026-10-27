package ru.despitechernobyl.core.anomaly;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Форма молний «Электры» (по видео-референсу автора): не деревья с неба, а «клубок», как у плазменного шара: из одной точки во все стороны
 * расходятся десятки тонких нитей, у каждой много ответвлений, концы как волоски. Плюс длинные молнии, что бьют далеко (в стены, землю, живых),
 * и ползущие по земле тонкие дуги в покое. Нить строится «смещением середины» (отрезок делится пополам, середина сдвигается вбок, и так несколько
 * раз с уменьшением сдвига): получаются и крупные изгибы, и мелкая зубчатость. Всё считается из числа-зерна, поэтому одинаковое зерно даёт
 * одинаковый рисунок (тесты {@code ElectraBoltsTest}); клиент берёт новое зерно каждый кадр анимации. Без Minecraft.
 */
public final class ElectraBolts {

    /** Одна ломаная нить: точки в мире, уровень ветвления (0 основная, 1 и 2 ответвления) и вес яркости 0..1. */
    public static final class Bolt {
        public final double[][] pts;
        public final int depth;
        public final double power;

        public Bolt(double[][] pts, int depth, double power) {
            this.pts = pts;
            this.depth = depth;
            this.power = power;
        }
    }

    /** Больше нитей в одном клубке не делаем (запас по скорости рисования). */
    public static final int MAX_BOLTS = 700;

    private ElectraBolts() {
    }

    // ---------- векторы

    private static double len(double[] v) {
        return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    private static double[] unit(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        return l < 1.0e-9 ? new double[] {0.0, 1.0, 0.0} : new double[] {x / l, y / l, z / l};
    }

    private static double[] randomUnit(Random rng) {
        return unit(rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian());
    }

    // ---------- излом

    /**
     * Ломаная от {@code a} к {@code b} смещением середины: {@code levels} делений (точек получается 2^levels + 1), сдвиг середины
     * {@code amp} от длины отрезка (случайно 40..100%), на каждом делении сдвиг уменьшается в 1.8 раза. Сдвиг идёт поперёк отрезка.
     */
    static double[][] jag(Random rng, double[] a, double[] b, int levels, double amp) {
        int n = (1 << levels) + 1;
        double[][] pts = new double[n][];
        pts[0] = a.clone();
        pts[n - 1] = b.clone();
        int step = n - 1;
        double scale = amp;
        while (step > 1) {
            int half = step / 2;
            for (int i = 0; i + step < n; i += step) {
                double[] p0 = pts[i];
                double[] p1 = pts[i + step];
                double dx = p1[0] - p0[0];
                double dy = p1[1] - p0[1];
                double dz = p1[2] - p0[2];
                double segLen = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double[] r = randomUnit(rng);
                // убираем из случайного вектора часть вдоль отрезка: сдвиг только вбок
                double dot = segLen < 1.0e-9 ? 0.0 : (r[0] * dx + r[1] * dy + r[2] * dz) / (segLen * segLen);
                double ox = r[0] - dx * dot;
                double oy = r[1] - dy * dot;
                double oz = r[2] - dz * dot;
                double ol = Math.sqrt(ox * ox + oy * oy + oz * oz);
                double k = ol < 1.0e-9 ? 0.0 : segLen * scale * (0.4 + 0.6 * rng.nextDouble()) / ol;
                pts[i + half] = new double[] {(p0[0] + p1[0]) * 0.5 + ox * k, (p0[1] + p1[1]) * 0.5 + oy * k, (p0[2] + p1[2]) * 0.5 + oz * k};
            }
            step = half;
            scale /= 1.8;
        }
        return pts;
    }

    /** Одна ломаная молния от {@code a} к {@code b} смещением середины (для «Плазмы»): те же излом и зерно, что у остальных нитей. */
    public static Bolt arc(long seed, double[] a, double[] b, int levels, double amp, double power) {
        return new Bolt(jag(new Random(seed), a, b, levels, amp), 0, power);
    }

    /** Длина луча из {@code start} по {@code dir}, обрезанная по земле (плоскость {@code groundY}): молния не уходит под землю, а упирается в неё. */
    static double clipToGround(double[] start, double[] dir, double length, double groundY) {
        if (dir[1] >= -1.0e-6) {
            return length;
        }
        double hit = (start[1] - groundY) / -dir[1];
        return Math.max(0.15, Math.min(length, hit));
    }

    /** Растит нить и её ответвления (до уровня 2). Ответвления отходят от случайных точек, чуть наружу от центра клубка; ниже земли не идут. */
    private static void grow(List<Bolt> out, Random rng, double[] start, double[] dir, double length, int depth, double[] center, double power,
                             double groundY) {
        if (out.size() >= MAX_BOLTS) {
            return;
        }
        int levels = depth == 0 ? 4 : depth == 1 ? 3 : 2;
        length = clipToGround(start, dir, length, groundY);
        double[] end = {start[0] + dir[0] * length, start[1] + dir[1] * length, start[2] + dir[2] * length};
        double[][] pts = jag(rng, start, end, levels, depth == 0 ? 0.16 : 0.2);
        for (double[] pt : pts) {
            if (pt[1] < groundY) {
                pt[1] = groundY; // излом не уводит точку под землю
            }
        }
        out.add(new Bolt(pts, depth, power));
        if (depth >= 2) {
            return;
        }
        double chance = depth == 0 ? 0.30 : 0.22;
        for (int i = 2; i < pts.length - 1; i++) {
            if (rng.nextDouble() >= chance) {
                continue;
            }
            double[] tangent = unit(pts[i + 1][0] - pts[i - 1][0], pts[i + 1][1] - pts[i - 1][1], pts[i + 1][2] - pts[i - 1][2]);
            double[] outward = unit(pts[i][0] - center[0], pts[i][1] - center[1], pts[i][2] - center[2]);
            double[] r = randomUnit(rng);
            double[] child = unit(tangent[0] * 0.5 + outward[0] * 0.25 + r[0] * 0.85, tangent[1] * 0.5 + outward[1] * 0.25 + r[1] * 0.85,
                    tangent[2] * 0.5 + outward[2] * 0.25 + r[2] * 0.85);
            double childLen = length * (0.22 + 0.32 * rng.nextDouble()) * (depth == 0 ? 1.0 : 0.75);
            grow(out, rng, pts[i], child, childLen, depth + 1, center, power * 0.85, groundY);
        }
    }

    // ---------- что рисуем

    /**
     * Клубок: {@code primaries} основных нитей из центра {@code (cx, cy, cz)} во все стороны (чуть чаще вверх), длиной 45..120% от
     * {@code reach}; нити, что идут вниз, упираются в землю на высоте {@code groundY}. Первые нити (не больше трёх) нацеливаются на
     * {@code targets} (живые существа рядом: молния бьёт в них).
     */
    public static List<Bolt> ball(long seed, double cx, double cy, double cz, double reach, int primaries, double[][] targets, double groundY) {
        Random rng = new Random(seed);
        List<Bolt> out = new ArrayList<>();
        double[] c = {cx, cy, cz};
        int aimed = targets == null ? 0 : Math.min(3, targets.length);
        for (int i = 0; i < Math.max(0, primaries); i++) {
            double[] dir;
            double length;
            if (i < aimed) {
                double[] t = targets[i];
                dir = unit(t[0] - cx, t[1] - cy, t[2] - cz);
                length = Math.max(0.5, len(new double[] {t[0] - cx, t[1] - cy, t[2] - cz}));
            } else {
                dir = randomUnit(rng);
                dir = unit(dir[0], dir[1] * 0.9 + 0.12, dir[2]); // шар, слегка вытянутый вверх
                length = reach * (0.45 + 0.75 * rng.nextDouble());
            }
            grow(out, rng, c, dir, length, 0, c, 1.0, groundY);
        }
        return out;
    }

    /**
     * Длинные молнии: {@code count} нитей из центра на 1.6..2.8 длины {@code reach}, больше вверх и в стороны. Клиент обрезает их по первому
     * твёрдому блоку, куда они попадают.
     */
    public static List<Bolt> longBolts(long seed, double cx, double cy, double cz, double reach, int count, double groundY) {
        Random rng = new Random(seed);
        List<Bolt> out = new ArrayList<>();
        double[] c = {cx, cy, cz};
        for (int i = 0; i < Math.max(0, count); i++) {
            double[] dir = randomUnit(rng);
            dir[1] = Math.abs(dir[1]) * 0.8 + 0.1; // в основном вверх и в стороны
            dir = unit(dir[0], dir[1], dir[2]);
            double length = reach * (1.6 + 1.2 * rng.nextDouble());
            double[] end = {cx + dir[0] * length, cy + dir[1] * length, cz + dir[2] * length};
            double[][] pts = jag(rng, c, end, 5, 0.14);
            out.add(new Bolt(pts, 0, 1.0));
            // два-три слабых ответвления
            int forks = 2 + rng.nextInt(2);
            for (int f = 0; f < forks; f++) {
                int idx = 4 + rng.nextInt(pts.length - 8);
                double[] t = unit(pts[idx + 1][0] - pts[idx - 1][0], pts[idx + 1][1] - pts[idx - 1][1], pts[idx + 1][2] - pts[idx - 1][2]);
                double[] r = randomUnit(rng);
                double[] cd = unit(t[0] * 0.5 + r[0], t[1] * 0.5 + r[1], t[2] * 0.5 + r[2]);
                grow(out, rng, pts[idx], cd, length * (0.12 + 0.18 * rng.nextDouble()), 1, c, 0.8, groundY);
            }
        }
        return out;
    }

    /**
     * Одна «ползущая» дуга для покоя: ломаная длиной 0.5..1.4 блока, лежит низко над землёй (на высоте {@code groundY}) в случайном месте зоны
     * радиуса {@code radius}. Анимацию (рост, угасание, лёгкую дрожь) делает {@link ElectraIdle} по времени, поэтому сама форма не меняется.
     */
    public static Bolt crawler(long seed, double cx, double groundY, double cz, double radius) {
        Random rng = new Random(seed);
        double ang = rng.nextDouble() * Math.PI * 2.0;
        double dist = Math.sqrt(rng.nextDouble()) * radius;
        double[] a = {cx + Math.cos(ang) * dist, groundY + 0.04, cz + Math.sin(ang) * dist};
        double ang2 = rng.nextDouble() * Math.PI * 2.0;
        double length = 0.5 + 0.9 * rng.nextDouble();
        double[] b = {a[0] + Math.cos(ang2) * length, groundY + 0.04, a[2] + Math.sin(ang2) * length};
        double[][] pts = jag(rng, a, b, 4, 0.38);
        for (double[] p : pts) {
            p[1] = groundY + 0.03 + Math.max(0.0, p[1] - groundY - 0.04) * 0.7; // держим низко: дуга ползёт по земле, лишь местами подскакивая
        }
        return new Bolt(pts, 0, 0.8);
    }
}
