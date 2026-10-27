package ru.despitechernobyl.core.anomaly;

/**
 * Вид аномалии «Плазма» (шар Теслы): стеклянный шар, из центра к стенке тянутся тонкие нити плазмы, которые медленно блуждают по шару; когда рядом
 * кто-то есть, нити тянутся в его сторону, а при ударе по живому из шара вылетает яркая молния. Здесь только числа без Minecraft; рисует
 * клиент ({@code PlasmaGlobe}). Всё считается от времени гладкими функциями (никаких перебросов по кадрам), тесты {@code PlasmaLookTest}.
 */
public final class PlasmaLook {

    /** Сколько секунд длится вспышка молнии после удара. */
    public static final double ZAP_SECONDS = 0.24;
    /** Как быстро нити тянутся к цели (доля в секунду) и как медленно и плавно возвращаются назад, когда цель ушла. */
    public static final double LEAN_RISE = 3.0;
    public static final double LEAN_FALL = 0.9;

    /** Из скольких точек состоит нить внутри шара. */
    public static final int FILAMENT_POINTS = 20;

    private PlasmaLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        double t = clamp01(x);
        return t * t * (3.0 - 2.0 * t);
    }

    /** Сколько нитей в шаре для зоны радиуса {@code radius} (от 9 до 16). */
    public static int filaments(int radius) {
        return Math.min(16, 8 + Math.max(1, radius));
    }

    private static void norm(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1.0e-9) {
            v[0] = 0.0;
            v[1] = 1.0;
            v[2] = 0.0;
            return;
        }
        v[0] /= l;
        v[1] /= l;
        v[2] /= l;
    }

    /**
     * Куда у нити {@code i} направлен конец в момент {@code time} (единичный вектор в {@code out}). Нить медленно ходит по шару: вокруг оси
     * со своей скоростью (до 0.7 рад/с) и качается вверх-вниз.
     */
    public static void filamentDirection(double[] out, long seed, int i, double time) {
        double phi0 = AnomalyNoise.rand(seed, i, 301) * Math.PI * 2.0;
        double speed = (0.15 + 0.35 * AnomalyNoise.rand(seed, i, 302)) * (AnomalyNoise.rand(seed, i, 303) < 0.5 ? -1.0 : 1.0);
        double wobble = Math.sin(time * 0.4 + AnomalyNoise.rand(seed, i, 304) * 6.28) * 0.5;
        double phi = phi0 + speed * time + wobble;
        double up0 = -0.8 + 1.7 * AnomalyNoise.rand(seed, i, 305);
        double up = Math.max(-0.95, Math.min(0.97, up0 + 0.25 * Math.sin(time * 0.33 + AnomalyNoise.rand(seed, i, 306) * 6.28)));
        double r = Math.sqrt(Math.max(0.0, 1.0 - up * up));
        out[0] = Math.cos(phi) * r;
        out[1] = up;
        out[2] = Math.sin(phi) * r;
    }

    /**
     * Тянет нить к цели: {@code base} (единичный вектор нити в покое) смешивается с направлением на цель {@code target} (единичный, из центра шара)
     * на долю {@code lean} (0..1); у каждой нити своё небольшое смещение вокруг цели, чтобы они не сливались в одну линию. Результат в {@code out}
     * единичный. Нити с чётным номером тянутся сильнее (остальные лишь слегка), поэтому у цели собирается пучок, а не весь шар.
     */
    public static void lean(double[] out, double[] base, double[] target, double lean, long seed, int i) {
        double amount = smooth(lean) * ((i & 1) == 0 ? 1.0 : 0.45); // плавное начало и конец: нить не дёргается при появлении и уходе цели
        double ox = (AnomalyNoise.rand(seed, i, 311) - 0.5) * 0.7;
        double oy = (AnomalyNoise.rand(seed, i, 312) - 0.5) * 0.7;
        double oz = (AnomalyNoise.rand(seed, i, 313) - 0.5) * 0.7;
        double tx = target[0] + ox;
        double ty = target[1] + oy;
        double tz = target[2] + oz;
        double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl < 1.0e-9) {
            tl = 1.0;
        }
        out[0] = base[0] * (1.0 - amount) + tx / tl * amount;
        out[1] = base[1] * (1.0 - amount) + ty / tl * amount;
        out[2] = base[2] * (1.0 - amount) + tz / tl * amount;
        norm(out);
    }

    /**
     * Нить внутри шара: плавная волнистая линия от {@code from} (центр) к {@code end} (стенка), {@link #FILAMENT_POINTS} точек в {@code out}
     * (массив {@code [FILAMENT_POINTS][3]}). Изгиб складывается из нескольких медленных волн, которые бегут вдоль нити со временем, поэтому
     * нить течёт, как настоящая плазма, а не перебрасывается новой формой каждый кадр; концы закреплены, посередине изгиб наибольший.
     */
    public static void filamentPath(double[][] out, double[] from, double[] end, long seed, int i, double time) {
        double ax = end[0] - from[0];
        double ay = end[1] - from[1];
        double az = end[2] - from[2];
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        double nx = len < 1.0e-9 ? 0.0 : ax / len;
        double ny = len < 1.0e-9 ? 1.0 : ay / len;
        double nz = len < 1.0e-9 ? 0.0 : az / len;
        // две оси поперёк нити
        double hx = Math.abs(ny) < 0.9 ? 0.0 : 1.0;
        double hy = Math.abs(ny) < 0.9 ? 1.0 : 0.0;
        double ux = ny * 0.0 - nz * hy;
        double uy = nz * hx - nx * 0.0;
        double uz = nx * hy - ny * hx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul;
        uy /= ul;
        uz /= ul;
        double vx = ny * uz - nz * uy;
        double vy = nz * ux - nx * uz;
        double vz = nx * uy - ny * ux;
        int n = out.length;
        for (int k = 0; k < n; k++) {
            double s = k / (double) (n - 1);
            double env = Math.pow(4.0 * s * (1.0 - s), 0.7);
            double offU = 0.0;
            double offV = 0.0;
            for (int m = 1; m <= 4; m++) {
                double amp = (m < 4 ? 0.13 : 0.022) * len / Math.pow(m, 0.8);
                double spatial = m < 4 ? 2.2 * m + 0.8 : 17.0;
                double w = m < 4 ? 0.6 + 0.9 * AnomalyNoise.rand(seed, i, 400 + m) : 3.2 + AnomalyNoise.rand(seed, i, 404);
                double sign = AnomalyNoise.rand(seed, i, 410 + m) < 0.5 ? -1.0 : 1.0;
                double p0 = AnomalyNoise.rand(seed, i, 420 + m) * 6.2832;
                double p1 = AnomalyNoise.rand(seed, i, 430 + m) * 6.2832;
                offU += amp * Math.sin(spatial * s + sign * w * time + p0);
                offV += amp * Math.cos(spatial * s * 0.8 - sign * w * 0.8 * time + p1);
            }
            offU *= env;
            offV *= env;
            double[] p = out[k];
            p[0] = from[0] + ax * s + ux * offU + vx * offV;
            p[1] = from[1] + ay * s + uy * offU + vy * offV;
            p[2] = from[2] + az * s + uz * offU + vz * offV;
        }
    }

    /** Мягкое мерцание яркости одной нити 0.75..1 (гладкое по времени, у каждой нити своё). */
    public static double filamentGlow(long seed, int i, double time) {
        double ph = AnomalyNoise.rand(seed, i, 440) * 6.2832;
        return 0.875 + 0.09 * Math.sin(time * (1.3 + AnomalyNoise.rand(seed, i, 441)) + ph) + 0.035 * Math.sin(time * 4.1 + ph * 2.0);
    }

    /** Яркость вспышки молни 0..1 через {@code t} секунд после удара: быстро вспыхивает, держится и гаснет к {@link #ZAP_SECONDS} в нуль. */
    public static double zapEnvelope(double t) {
        if (t < 0.0 || t >= ZAP_SECONDS) {
            return 0.0;
        }
        if (t < 0.04) {
            return smooth(t / 0.04);
        }
        if (t < 0.1) {
            return 1.0;
        }
        return 1.0 - smooth((t - 0.1) / (ZAP_SECONDS - 0.1));
    }

    /** Мягкое мерцание свечения шара 0.8..1.15, гладкое по времени (у каждого шара своё). */
    public static double flicker(double time, long seed) {
        double ph = AnomalyNoise.rand(seed, 0, 321) * 6.28;
        return 0.97 + 0.10 * Math.sin(time * 3.1 + ph) + 0.05 * Math.sin(time * 7.3 + ph * 1.7) - 0.02;
    }

    /**
     * Непрозрачность стеклянной стенки: у краешка (взгляд вскользь, {@code facing} около 0) стекло заметно ярче, чем по центру (взгляд в упор,
     * {@code facing} около 1), как у настоящего стекла.
     *
     * @param facing модуль косинуса угла между направлением на камеру и нормалью стенки, 0..1
     */
    public static double shellAlpha(double facing) {
        double edge = 1.0 - clamp01(facing);
        return 0.05 + 0.50 * edge * edge * edge;
    }

    /** Блик на стекле 0..1: яркое пятно там, где нормаль смотрит на источник света ({@code cosToLight} от -1 до 1). */
    public static double highlight(double cosToLight) {
        if (cosToLight <= 0.0) {
            return 0.0;
        }
        double c = Math.pow(cosToLight, 28.0);
        return c;
    }
}
