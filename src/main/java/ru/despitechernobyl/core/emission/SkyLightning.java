package ru.despitechernobyl.core.emission;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Форма небесной молнии выброса: дерево, как на референсе автора (фото Припяти): ствол от тучи к горизонту, от него расходятся ветви,
 * от ветвей ветки поменьше, а у самой тучи несколько длинных ветвей растекаются вбок под её краем. Строится в углах неба (смещение по горизонту
 * и высота над горизонтом), потом переводится в точки на сфере радиусом {@code radius} вокруг глаза игрока: это нужно, чтобы молния выглядела
 * плоским рисунком на небе, а не объёмной палкой. Излом считается смещением середины: отрезок делится пополам, середина сдвигается вбок, и так несколько
 * раз с уменьшением сдвига (крупные изгибы и мелкая зубчатость). Одинаковое зерно даёт одинаковый рисунок (тесты {@code SkyLightningTest}).
 * Это правила (ядро): без Minecraft.
 */
public final class SkyLightning {

    /** Ломаная нить: точки на сфере вокруг глаза, уровень ветвления (0 ствол, 1 и 2 ветви) и вес яркости 0..1. */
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

    /** Больше нитей в одной молнии не делаем (запас по скорости рисования). */
    public static final int MAX_BOLTS = 90;

    private SkyLightning() {
    }

    /**
     * Молния с вершиной в направлении {@code azimuth} (радианы, 0 это ось z, растёт к оси x) на высоте {@code topElevation} над горизонтом и
     * основанием на высоте {@code bottomElevation} (может быть чуть ниже горизонта: нижний конец спрячет земля). Ствол немного уходит вбок:
     * {@code sway} (радианы, общий уход). Точки лежат на сфере радиуса {@code radius}.
     */
    public static List<Bolt> generate(long seed, double azimuth, double topElevation, double bottomElevation, double sway, double radius) {
        Random rng = new Random(seed);
        List<double[][]> flat = new ArrayList<>();
        List<int[]> meta = new ArrayList<>(); // уровень ветвления
        List<Double> powers = new ArrayList<>();

        double[] top = {0.0, topElevation};
        double[] bottom = {sway * (0.5 + 0.5 * rng.nextDouble()) * (rng.nextBoolean() ? 1.0 : -1.0), bottomElevation};
        double[][] trunk = chaikin(jag(rng, top, bottom, 7, 0.085, 2.1));
        flat.add(trunk);
        meta.add(new int[] {0});
        powers.add(1.0);
        double trunkLen = dist(top, bottom);

        // ветви от ствола: чаще у тучи (верхняя пятая часть: длинные, растекаются вбок), реже ниже
        for (int i = 3; i < trunk.length - 2 && flat.size() < MAX_BOLTS; i++) {
            double along = i / (double) (trunk.length - 1);
            boolean nearCloud = along < 0.22;
            double chance = nearCloud ? 0.085 : 0.034; // точек у ствола в четыре раза больше, чем раньше: шанс на точку меньше
            if (rng.nextDouble() >= chance) {
                continue;
            }
            double[] tangent = unit2(trunk[i + 1][0] - trunk[i - 1][0], trunk[i + 1][1] - trunk[i - 1][1]);
            double side = rng.nextBoolean() ? 1.0 : -1.0;
            double angle = Math.toRadians(25.0 + 50.0 * rng.nextDouble()) * side;
            double[] dir = rotate(tangent, angle);
            if (!nearCloud) {
                dir = unit2(dir[0], Math.min(dir[1], -0.35)); // ниже тучи ветви идут вниз, как у настоящей молнии
            }
            double length = trunkLen * (nearCloud ? 0.30 + 0.55 * rng.nextDouble() : 0.12 + 0.28 * rng.nextDouble());
            grow(flat, meta, powers, rng, trunk[i], dir, length, 1, 0.7, bottomElevation - 0.06);
        }
        // поверху у самой тучи ещё две-три длинные нити почти вдоль неё
        int crawl = 2 + rng.nextInt(2);
        for (int k = 0; k < crawl && flat.size() < MAX_BOLTS; k++) {
            int i = 2 + rng.nextInt(Math.max(1, trunk.length / 7));
            double side = rng.nextBoolean() ? 1.0 : -1.0;
            double[] dir = unit2(side * (0.9 + 0.5 * rng.nextDouble()), 0.25 * (rng.nextDouble() - 0.4));
            grow(flat, meta, powers, rng, trunk[i], dir, trunkLen * (0.5 + 0.7 * rng.nextDouble()), 1, 0.55, bottomElevation - 0.06);
        }

        List<Bolt> out = new ArrayList<>(flat.size());
        for (int b = 0; b < flat.size(); b++) {
            double[][] p2 = flat.get(b);
            double[][] p3 = new double[p2.length][];
            for (int i = 0; i < p2.length; i++) {
                p3[i] = toSphere(azimuth + p2[i][0], p2[i][1], radius);
            }
            out.add(new Bolt(p3, meta.get(b)[0], powers.get(b)));
        }
        return out;
    }

    /** Точка на сфере радиуса {@code radius}: азимут {@code az} (0 ось z, растёт к оси x), высота {@code el} над горизонтом. */
    public static double[] toSphere(double az, double el, double radius) {
        double c = Math.cos(el);
        return new double[] {radius * c * Math.sin(az), radius * Math.sin(el), radius * c * Math.cos(az)};
    }

    /** Растит ветвь и её веточки (до уровня 2); ветви не опускаются ниже {@code floor}. */
    private static void grow(List<double[][]> flat, List<int[]> meta, List<Double> powers, Random rng, double[] start, double[] dir, double length,
                             int depth, double power, double floor) {
        if (flat.size() >= MAX_BOLTS) {
            return;
        }
        double[] end = {start[0] + dir[0] * length, Math.max(floor, start[1] + dir[1] * length)};
        double[][] pts = chaikin(jag(rng, start, end, depth == 1 ? 6 : 5, 0.10, 2.0));
        flat.add(pts);
        meta.add(new int[] {depth});
        powers.add(power);
        if (depth >= 2) {
            return;
        }
        for (int i = 2; i < pts.length - 1 && flat.size() < MAX_BOLTS; i++) {
            if (rng.nextDouble() >= 0.045) {
                continue;
            }
            double[] tangent = unit2(pts[i + 1][0] - pts[i - 1][0], pts[i + 1][1] - pts[i - 1][1]);
            double[] child = rotate(tangent, Math.toRadians(22.0 + 38.0 * rng.nextDouble()) * (rng.nextBoolean() ? 1.0 : -1.0));
            child = unit2(child[0], Math.min(child[1], -0.2));
            grow(flat, meta, powers, rng, pts[i], child, length * (0.25 + 0.30 * rng.nextDouble()), depth + 1, power * 0.65, floor);
        }
    }

    /**
     * Сглаживает углы ломаной (один проход Чайкина): каждый угол срезается, получается живой изгиб без прямых углов-«ступенек»; начало и конец
     * остаются на месте. Мелкая неровность сохраняется, потому что после смещения середины отрезки уже очень короткие.
     */
    static double[][] chaikin(double[][] p) {
        int n = p.length;
        if (n < 3) {
            return p;
        }
        List<double[]> out = new ArrayList<>(2 * n);
        out.add(p[0]);
        for (int i = 0; i < n - 1; i++) {
            if (i > 0) {
                out.add(new double[] {0.75 * p[i][0] + 0.25 * p[i + 1][0], 0.75 * p[i][1] + 0.25 * p[i + 1][1]});
            }
            if (i < n - 2) {
                out.add(new double[] {0.25 * p[i][0] + 0.75 * p[i + 1][0], 0.25 * p[i][1] + 0.75 * p[i + 1][1]});
            }
        }
        out.add(p[n - 1]);
        return out.toArray(new double[0][]);
    }

    /** Ломаная от {@code a} к {@code b} смещением середины: {@code levels} делений (точек 2^levels + 1), сдвиг уменьшается в {@code decay} раз на каждом делении. */
    static double[][] jag(Random rng, double[] a, double[] b, int levels, double amp, double decay) {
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
                double segLen = Math.sqrt(dx * dx + dy * dy);
                double nx = segLen < 1.0e-12 ? 0.0 : -dy / segLen;
                double ny = segLen < 1.0e-12 ? 0.0 : dx / segLen;
                double shift = segLen * scale * (rng.nextDouble() * 2.0 - 1.0) * (0.45 + 0.55 * rng.nextDouble());
                pts[i + half] = new double[] {(p0[0] + p1[0]) * 0.5 + nx * shift, (p0[1] + p1[1]) * 0.5 + ny * shift};
            }
            step = half;
            scale /= decay;
        }
        return pts;
    }

    private static double dist(double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        return Math.sqrt(dx * dx + dy * dy);
    }

    private static double[] unit2(double x, double y) {
        double l = Math.sqrt(x * x + y * y);
        return l < 1.0e-12 ? new double[] {0.0, -1.0} : new double[] {x / l, y / l};
    }

    private static double[] rotate(double[] v, double angle) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        return new double[] {v[0] * c - v[1] * s, v[0] * s + v[1] * c};
    }
}
