package ru.despitechernobyl.core.artifact.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Расчёт эффектов артефакта по времени: положение и яркость искр, вспышки электрических дуг и их форма, «дыхание» ореола и прозрачности.
 * Всё считается из номера эффекта, зерна артефакта и времени в секундах без хранения состояния: один и тот же момент всегда рисуется одинаково
 * (проверяется тестами), а десяток одинаковых артефактов рядом не мигает синхронно, потому что у каждого своё зерно.
 * Расстояния в «размерах модели» (1 это самая большая сторона). Центр эффектов подаёт вызывающий (середина модели по высоте).
 * Это правила (ядро): без Minecraft.
 */
public final class ArtifactFxMath {

    private ArtifactFxMath() {
    }

    /** Одно случайное число 0..1 из зерна и трёх целых (одинаковые входы дают одинаковый результат). */
    public static double hash01(long seed, int a, int b, int c) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xC2B2AE3D27D4EB4FL + b * 0x165667B19E3779F9L + c * 0x27D4EB2F165667C5L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 11) / (double) (1L << 53);
    }

    /** Плавное «дыхание»: множитель вокруг единицы, {@code amount} 0..1 (доля), {@code speed} циклов в секунду. */
    public static double breathe(double amount, double speed, double seconds, long seed) {
        if (amount <= 0.0 || speed <= 0.0) {
            return 1.0;
        }
        double phase = hash01(seed, 7, 0, 0) * Math.PI * 2.0;
        return 1.0 - amount * 0.5 + amount * 0.5 * Math.sin(seconds * speed * Math.PI * 2.0 + phase);
    }

    /** Состояние одной искры: положение (x, y, z), прозрачность и размер. */
    public static final class Spark {
        public double x;
        public double y;
        public double z;
        public double alpha;
        public double size;
    }

    /**
     * Искра номер {@code i} в момент {@code seconds}: появляется у модели в облаке радиуса {@code spread}, поднимается и плавно гаснет; потом
     * на её месте рождается новая в другом месте. Высота старта от низа до {@code height} (высота модели в размерах модели).
     */
    public static Spark spark(ArtifactFx fx, long seed, int i, double seconds, double height, Spark out) {
        double life = fx.getSparkLife() * (0.7 + 0.6 * hash01(seed, i, 1, 0));
        double t = seconds / life + hash01(seed, i, 2, 0);
        int cycle = (int) Math.floor(t);
        double f = t - cycle;
        double angle = hash01(seed, i, 3, cycle) * Math.PI * 2.0;
        double radius = fx.getSparkSpread() * Math.sqrt(hash01(seed, i, 4, cycle)) * (0.5 + 0.5 * hash01(seed, i, 5, cycle));
        double startY = height * (0.05 + 0.9 * hash01(seed, i, 6, cycle));
        double speed = 0.6 + 0.8 * hash01(seed, i, 7, cycle);
        double wobble = Math.sin(f * 6.0 + hash01(seed, i, 8, cycle) * 6.28) * 0.05 * fx.getSparkSpread();
        out.x = Math.cos(angle) * radius + wobble;
        out.z = Math.sin(angle) * radius - wobble;
        out.y = startY + fx.getSparkRise() * speed * f;
        out.alpha = Math.sin(Math.PI * f); // плавно вспыхивает и гаснет
        out.alpha *= out.alpha > 0.0 ? 1.0 : 0.0;
        out.size = fx.getSparkSize() * (0.6 + 0.8 * hash01(seed, i, 9, cycle)) * (1.0 - 0.45 * f);
        return out;
    }

    /** Вспышка дуги: зерно формы (меняется несколько раз за вспышку, дуга «дёргается») и яркость 0..1. */
    public static final class Flash {
        public long shape;
        public double brightness;
    }

    /**
     * Дуга номер {@code i} в момент {@code seconds}: возвращает {@code out}, если сейчас идёт вспышка, иначе {@code null}. Вспышки редкие и короткие
     * (около 0.1..0.22 секунды), форма за вспышку меняется каждые 0.045 секунды, яркость мерцает и спадает к концу.
     */
    public static Flash arc(ArtifactFx fx, long seed, int i, double seconds, Flash out) {
        double cycle = fx.getArcPeriod() * (0.6 + 0.8 * hash01(seed, i, 20, 0));
        double t = seconds / cycle + hash01(seed, i, 21, 0);
        int index = (int) Math.floor(t);
        double u = (t - index) * cycle;
        double start = hash01(seed, i, 22, index) * cycle * 0.65;
        double duration = 0.10 + 0.12 * hash01(seed, i, 23, index);
        if (u < start || u > start + duration) {
            return null;
        }
        double k = (u - start) / duration;
        int step = (int) Math.floor((u - start) / 0.045);
        out.shape = seed * 31L + index * 131L + i * 7L + step;
        double flicker = (step % 2 == 0) ? 1.0 : 0.65;
        out.brightness = (1.0 - 0.7 * k) * flicker;
        return out;
    }

    /**
     * Форма электрической дуги: основная ломаная от точки на небольшом расстоянии от центра в случайную сторону на длину {@code length} и,
     * с вероятностью около половины, одно ответвление от её середины. Излом делением пополам со сдвигом середины вбок (как у молний аномалий).
     * Каждая ломаная это массив точек {x, y, z}.
     */
    public static List<double[][]> arcShape(long shape, double[] center, double length) {
        Random rng = new Random(shape);
        double[] dir = randomUnit(rng);
        dir[1] = dir[1] * 0.6 + 0.1; // чуть вверх: дуги бьют во все стороны, но реже в землю
        normalize(dir);
        double inner = 0.12 + 0.1 * rng.nextDouble();
        double[] a = {center[0] + dir[0] * inner, center[1] + dir[1] * inner, center[2] + dir[2] * inner};
        double[] bend = randomUnit(rng);
        double[] end = {a[0] + (dir[0] + bend[0] * 0.35) * length, a[1] + (dir[1] + bend[1] * 0.35) * length, a[2] + (dir[2] + bend[2] * 0.35) * length};
        List<double[][]> out = new ArrayList<>();
        double[][] main = jag(rng, a, end, 3, 0.22);
        out.add(main);
        if (rng.nextDouble() < 0.5) {
            double[] from = main[main.length / 2];
            double[] side = randomUnit(rng);
            double l2 = length * (0.35 + 0.25 * rng.nextDouble());
            double[] to = {from[0] + side[0] * l2, from[1] + side[1] * l2, from[2] + side[2] * l2};
            out.add(jag(rng, from, to, 2, 0.25));
        }
        return out;
    }

    private static double[][] jag(Random rng, double[] a, double[] b, int levels, double amp) {
        int n = (1 << levels) + 1;
        double[][] pts = new double[n][];
        pts[0] = a.clone();
        pts[n - 1] = b.clone();
        double[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        double len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        double shift = len * amp;
        int step = n - 1;
        while (step > 1) {
            int half = step / 2;
            for (int i = half; i < n - 1; i += step) {
                double[] p0 = pts[i - half];
                double[] p1 = pts[i + half];
                double[] mid = {(p0[0] + p1[0]) / 2, (p0[1] + p1[1]) / 2, (p0[2] + p1[2]) / 2};
                double[] r = randomUnit(rng);
                double s = shift * (0.4 + 0.6 * rng.nextDouble());
                pts[i] = new double[] {mid[0] + r[0] * s, mid[1] + r[1] * s, mid[2] + r[2] * s};
            }
            shift /= 1.8;
            step = half;
        }
        return pts;
    }

    private static double[] randomUnit(Random rng) {
        double[] v = {rng.nextGaussian(), rng.nextGaussian(), rng.nextGaussian()};
        normalize(v);
        return v;
    }

    private static void normalize(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1.0e-9) {
            v[0] = 0.0;
            v[1] = 1.0;
            v[2] = 0.0;
        } else {
            v[0] /= l;
            v[1] /= l;
            v[2] /= l;
        }
    }
}
