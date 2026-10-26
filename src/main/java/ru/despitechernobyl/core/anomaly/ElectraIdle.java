package ru.despitechernobyl.core.anomaly;

import java.util.ArrayList;
import java.util.List;

/**
 * Покой «Электры»: плавная непрерывная анимация без рваного мерцания и без пустых кадров. Три «дорожки» по очереди запускают тонкие дуги,
 * что ползут по земле: дуга <b>растёт</b> от одного конца (голова), держится, потом её хвост догоняет голову, и она гаснет. У дорожек разные
 * периоды (1.4..2.2 с) и сдвиги, поэтому почти всегда видна хотя бы одна дуга. Всё считается от времени (не от номера кадра), поэтому на любой
 * частоте кадров движение одинаково плавное. Без Minecraft; плавность проверяют тесты {@code ElectraIdleTest}.
 * <p>
 * В отличие от разряда и зарядки (там рваное мерцание 30 раз в секунду, как в референсе), в покое всё гладкое: прежний вариант
 * пересоздавал искорки 10 раз в секунду и половину времени не показывал ничего, поэтому выглядел как слайд-шоу.
 */
public final class ElectraIdle {

    /** Сколько дуг живёт одновременно (по одной на дорожку). */
    public static final int LANES = 3;

    private ElectraIdle() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    // ---------- время дорожки

    /** Период одной дуги на дорожке {@code lane}, секунд (1.4..2.2, у каждой дорожки свой). */
    public static double period(long seed, int lane) {
        return 1.4 + 0.8 * ElectraLook.rand(seed, lane, 101);
    }

    /** Сдвиг дорожки, секунд: дорожки не начинают дуги одновременно. */
    public static double offset(long seed, int lane) {
        return period(seed, lane) * ElectraLook.rand(seed, lane, 102);
    }

    /** Номер дуги на дорожке в момент {@code time} (при смене номера рисуется новая дуга в новом месте). */
    public static long cycle(long seed, int lane, double time) {
        return (long) Math.floor((time + offset(seed, lane)) / period(seed, lane));
    }

    /** Доля жизни текущей дуги 0..1. */
    public static double phase(long seed, int lane, double time) {
        double x = (time + offset(seed, lane)) / period(seed, lane);
        return x - Math.floor(x);
    }

    // ---------- кривые жизни дуги (все гладкие и в начале, и в конце равны нулю)

    /** Яркость дуги: плавно разгорается, держится, плавно гаснет; в начале и в конце ноль. */
    public static double alpha(double u) {
        return smooth(u / 0.25) * (1.0 - smooth((u - 0.55) / 0.45));
    }

    /** Докуда дошла голова дуги (доля длины 0..1): быстро растёт в первой половине жизни. */
    public static double head(double u) {
        return smooth(u / 0.5);
    }

    /** Откуда видно дугу (хвост, доля длины 0..1): стоит на месте и в конце жизни догоняет голову, дуга «съедается». */
    public static double tail(double u) {
        return smooth((u - 0.4) / 0.6);
    }

    // ---------- форма дуги в данный момент

    private static double[] interp(double[][] pts, double s) {
        int i0 = (int) Math.floor(s);
        if (i0 >= pts.length - 1) {
            return pts[pts.length - 1].clone();
        }
        double f = s - i0;
        double[] a = pts[i0];
        double[] b = pts[i0 + 1];
        return new double[] {a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    /** Горизонтальная нормаль к ломаной в каждой вершине (по соседним вершинам), единичная; для точек между вершинами её интерполируют. */
    private static double[][] normals(double[][] pts) {
        double[][] nrm = new double[pts.length][2];
        for (int i = 0; i < pts.length; i++) {
            double[] a = pts[Math.max(0, i - 1)];
            double[] b = pts[Math.min(pts.length - 1, i + 1)];
            double dx = b[0] - a[0];
            double dz = b[2] - a[2];
            double l = Math.hypot(dx, dz);
            if (l < 1.0e-9) {
                nrm[i][0] = 0.0;
                nrm[i][1] = 0.0;
            } else {
                nrm[i][0] = -dz / l;
                nrm[i][1] = dx / l;
            }
        }
        return nrm;
    }

    /** Лёгкая дрожь точки с положением {@code s} вдоль дуги: гладкая по времени и по {@code s}, размах около 3 см. */
    private static double wiggle(double s, double time, int lane) {
        return 0.03 * Math.sin(time * 6.5 + s * 0.9 + lane * 2.1) * (0.6 + 0.4 * Math.sin(time * 3.1 + s * 0.37));
    }

    /** Лёгкое подпрыгивание точки над землёй (не ниже 1 см над основой дуги): гладкое по времени, размах до 1.5 см. */
    private static double hop(double s, double time, int lane) {
        return 0.015 * (1.0 + Math.sin(time * 5.3 + s * 1.3 + lane * 1.7)) * 0.5;
    }

    /**
     * Видимая часть дуги {@code pts} в момент жизни {@code u} и времени {@code time}: от хвоста до головы (концы вычислены между вершинами, поэтому
     * рост идёт плавно, без скачков по вершинам) и с лёгкой дрожью. Пустой массив, если дуги пока нет или она уже съедена.
     */
    public static double[][] pose(double[][] pts, double u, double time, int lane) {
        int n = pts.length;
        double h = head(u) * (n - 1);
        double t = tail(u) * (n - 1);
        if (n < 2 || h - t < 1.0e-3) {
            return new double[0][];
        }
        double[][] nrm = normals(pts);
        List<double[]> out = new ArrayList<>();
        addPoint(out, pts, nrm, t, time, lane);
        for (int i = (int) Math.floor(t) + 1; i < h; i++) {
            addPoint(out, pts, nrm, i, time, lane);
        }
        addPoint(out, pts, nrm, h, time, lane);
        return out.toArray(new double[0][]);
    }

    private static void addPoint(List<double[]> out, double[][] pts, double[][] nrm, double s, double time, int lane) {
        double[] p = interp(pts, s);
        int i0 = Math.min(pts.length - 1, (int) Math.floor(s));
        int i1 = Math.min(pts.length - 1, i0 + 1);
        double f = s - i0;
        double nx = nrm[i0][0] + (nrm[i1][0] - nrm[i0][0]) * f;
        double nz = nrm[i0][1] + (nrm[i1][1] - nrm[i0][1]) * f;
        double w = wiggle(s, time, lane);
        out.add(new double[] {p[0] + nx * w, p[1] + hop(s, time, lane), p[2] + nz * w});
    }

    // ---------- свет и общее появление покоя

    /** Тихий голубой свет покоя (до учёта времени суток): медленно «дышит» от 0.05 до 0.17, гладко по времени. */
    public static double glow(double time, long seed) {
        double ph = ElectraLook.rand(seed, 7, 41) * Math.PI * 2.0;
        return 0.11 + 0.035 * Math.sin(time * 1.1 + ph) + 0.02 * Math.sin(time * 2.3 + 1.7 * ph);
    }

    /**
     * Насколько виден покой 0..1: при зарядке быстро гаснет (за четверть секунды), на время клубка скрыт, после хвоста плавно возвращается за
     * 0.8 с. Нет скачков на стыках состояний.
     *
     * @param charge доля зарядки 0..1 (0, если не заряжается)
     * @param blastT секунд после разряда или отрицательное, если разряда нет
     */
    public static double fade(double charge, double blastT) {
        if (blastT >= 0.0) {
            return smooth((blastT - ElectraLook.TOTAL_SECONDS) / 0.8);
        }
        return 1.0 - smooth(charge * 4.0);
    }
}
