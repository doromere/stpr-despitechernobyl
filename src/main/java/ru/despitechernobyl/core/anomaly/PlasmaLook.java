package ru.despitechernobyl.core.anomaly;

/**
 * Вид аномалии «Плазма» (шар Теслы): стеклянный шар, из центра к стенке тянутся тонкие нити плазмы, которые медленно блуждают по шару; когда рядом
 * кто-то есть, нити тянутся в его сторону, а при ударе по живому из шара вылетает яркая молния. Здесь только числа без Minecraft; рисует
 * клиент ({@code PlasmaGlobe}). Всё считается от времени гладкими функциями (никаких перебросов по кадрам), тесты {@code PlasmaLookTest}.
 */
public final class PlasmaLook {

    /** Сколько секунд длится вспышка молнии после удара. */
    public static final double ZAP_SECONDS = 0.24;
    /** Как быстро нити тянутся к цели (доля в секунду) и как быстро возвращаются. */
    public static final double LEAN_RISE = 3.0;
    public static final double LEAN_FALL = 1.6;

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
        double amount = clamp01(lean) * ((i & 1) == 0 ? 1.0 : 0.45);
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
