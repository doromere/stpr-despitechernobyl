package ru.despitechernobyl.core.anomaly;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Молнии «Электры» на земле (правка по просьбе автора: аномалия срабатывала в воздухе). При разряде из ядра в землю бьют толстые молнии
 * ({@code strikes}), а от мест удара по земле во все стороны разбегаются и ветвятся тонкие дуги ({@code arcs}): они ползут низко над
 * поверхностью, лишь местами подскакивая, и не выходят за радиус зоны. Всё считается из числа-зерна (одинаковое зерно даёт одинаковый рисунок),
 * клиент берёт новое зерно каждый кадр анимации, как у клубка. Дуги хранятся по порядку «от центра наружу», поэтому {@link #partial}
 * показывает их рост. Без Minecraft; ровная земля на высоте {@code groundY} (как и у остального вида электры).
 */
public final class ElectraFloor {

    /** Над землёй дуга держится на таком расстоянии (чтобы не мигала внутри блока). */
    public static final double LIFT = 0.04;
    /** Самый высокий «подскок» дуги над землёй. */
    public static final double MAX_HOP = 0.30;

    /** Что получилось: молнии с неба, дуги по земле и места ударов (x, z). */
    public static final class Floor {
        public final List<ElectraBolts.Bolt> strikes = new ArrayList<>();
        public final List<ElectraBolts.Bolt> arcs = new ArrayList<>();
        public final List<double[]> impacts = new ArrayList<>();
    }

    private ElectraFloor() {
    }

    /**
     * Места ударов в землю: {@code count} точек вокруг центра на расстоянии 0.15..0.75 радиуса, равномерно по кругу со случайным сдвигом
     * (чтобы удары не сбивались в одну сторону).
     */
    public static List<double[]> impacts(long seed, double cx, double cz, double radius, int count) {
        Random rng = new Random(seed ^ 0x5DEECE66DL);
        List<double[]> out = new ArrayList<>();
        double start = rng.nextDouble() * Math.PI * 2.0;
        for (int i = 0; i < count; i++) {
            double ang = start + (i + 0.6 * (rng.nextDouble() - 0.5)) * Math.PI * 2.0 / Math.max(1, count);
            double dist = radius * (0.15 + 0.6 * rng.nextDouble());
            out.add(new double[] {cx + Math.cos(ang) * dist, cz + Math.sin(ang) * dist});
        }
        return out;
    }

    /**
     * Молнии на земле.
     *
     * @param coreY   высота ядра, откуда бьют молнии
     * @param radius  радиус зоны: дальше него дуги не идут
     * @param arcs    сколько основных дуг пустить по земле (у каждой ещё ответвления)
     * @param strikes сколько молний ударяет с высоты ядра в землю (0 при зарядке: там только короткие дуги)
     */
    public static Floor build(long seed, double cx, double groundY, double cz, double coreY, double radius, int arcs, int strikes) {
        Floor floor = new Floor();
        Random rng = new Random(seed);
        double[] core = {cx, coreY, cz};
        floor.impacts.addAll(impacts(seed, cx, cz, radius, Math.max(0, strikes)));
        for (double[] hit : floor.impacts) {
            double[] end = {hit[0], groundY + LIFT, hit[1]};
            double[][] pts = ElectraBolts.jag(rng, core, end, 4, 0.14);
            for (double[] p : pts) {
                p[1] = Math.max(p[1], groundY + LIFT);
            }
            floor.strikes.add(new ElectraBolts.Bolt(pts, 0, 1.0));
        }
        for (int i = 0; i < Math.max(0, arcs) && floor.arcs.size() < ElectraBolts.MAX_BOLTS; i++) {
            double sx;
            double sz;
            double heading;
            if (!floor.impacts.isEmpty() && rng.nextDouble() < 0.8) {
                double[] hit = floor.impacts.get(rng.nextInt(floor.impacts.size()));
                sx = hit[0];
                sz = hit[1];
                double outward = Math.atan2(hit[1] - cz, hit[0] - cx);
                heading = outward + rng.nextGaussian() * 1.1; // от места удара в любую сторону, чаще наружу
            } else {
                sx = cx;
                sz = cz;
                heading = rng.nextDouble() * Math.PI * 2.0;
            }
            double length = radius * (0.35 + 0.65 * rng.nextDouble());
            creep(floor.arcs, rng, sx, sz, heading, length, 0, cx, cz, radius, groundY, 1.0);
        }
        return floor;
    }

    /** Одна дуга по земле и её ответвления (до уровня 2). Точки идут от начала наружу. */
    private static void creep(List<ElectraBolts.Bolt> out, Random rng, double sx, double sz, double heading, double length, int depth,
                              double cx, double cz, double radius, double groundY, double power) {
        if (out.size() >= ElectraBolts.MAX_BOLTS || length < 0.15) {
            return;
        }
        int steps = depth == 0 ? 14 : depth == 1 ? 9 : 6;
        double step = length / steps;
        double wobble = depth == 0 ? 0.42 : 0.55;
        List<double[]> pts = new ArrayList<>();
        double x = sx;
        double z = sz;
        double h = heading;
        pts.add(new double[] {x, groundY + LIFT, z});
        for (int i = 1; i <= steps; i++) {
            h += rng.nextGaussian() * wobble;
            x += Math.cos(h) * step;
            z += Math.sin(h) * step;
            double dx = x - cx;
            double dz = z - cz;
            if (dx * dx + dz * dz > radius * radius) {
                break; // за границу зоны не уходим
            }
            double hop = rng.nextDouble() < 0.18 ? MAX_HOP * rng.nextDouble() : 0.0;
            pts.add(new double[] {x, groundY + LIFT + hop, z});
        }
        if (pts.size() < 2) {
            return;
        }
        double[][] arr = pts.toArray(new double[0][]);
        out.add(new ElectraBolts.Bolt(arr, depth, power));
        if (depth >= 2) {
            return;
        }
        double chance = depth == 0 ? 0.24 : 0.16;
        for (int i = 3; i < arr.length - 1; i++) {
            if (rng.nextDouble() >= chance) {
                continue;
            }
            double side = rng.nextBoolean() ? 1.0 : -1.0;
            double dirNow = Math.atan2(arr[i + 1][2] - arr[i - 1][2], arr[i + 1][0] - arr[i - 1][0]);
            double childHeading = dirNow + side * (0.5 + 0.7 * rng.nextDouble());
            double childLen = length * (1.0 - i / (double) arr.length) * (0.45 + 0.35 * rng.nextDouble());
            creep(out, rng, arr[i][0], arr[i][2], childHeading, childLen, depth + 1, cx, cz, radius, groundY, power * 0.85);
        }
    }

    /** Первые {@code fraction} (0..1) точек нити: так дуга «растёт» от начала. Не меньше двух точек. */
    public static ElectraBolts.Bolt partial(ElectraBolts.Bolt b, double fraction) {
        int n = b.pts.length;
        double f = fraction < 0.0 ? 0.0 : fraction > 1.0 ? 1.0 : fraction;
        int keep = Math.max(2, (int) Math.ceil(f * n));
        if (keep >= n) {
            return b;
        }
        double[][] cut = new double[keep][];
        System.arraycopy(b.pts, 0, cut, 0, keep);
        return new ElectraBolts.Bolt(cut, b.depth, b.power);
    }
}
