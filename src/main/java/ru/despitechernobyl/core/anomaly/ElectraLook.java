package ru.despitechernobyl.core.anomaly;

/**
 * Ритм и яркость внешнего вида «Электры» по видео-референсу автора (кадры из игры: клубок тонких молний из одной точки, ядро, подсветка
 * окружения). Здесь только числа без Minecraft; рисует всё клиент ({@code ElectraArcs}).
 * <ul>
 * <li><b>Зарядка</b> (по сигналу сервера): ядро разгорается, нитей всё больше, свет мерцает сильнее, мир темнеет.</li>
 * <li><b>Клубок</b> ({@link #BALL_SECONDS} с после разряда): десятки тонких ветвистых нитей во все стороны, рисунок каждый кадр новый.</li>
 * <li><b>Хвост</b> ({@link #TAIL_SECONDS} с): остаются одна-три длинные молнии, свет гаснет.</li>
 * <li><b>Покой:</b> тихо, по земле плавно ползут и гаснут тонкие дуги ({@link ElectraIdle}); никакого рваного мерцания.</li>
 * </ul>
 * Мерцание разряда и зарядки не плавное, а рваное (в референсе каждый кадр свой): значения берутся из {@link #rand} по номеру кадра {@link #slot}.
 * В покое рваного мерцания нет, там всё плавно по времени.
 */
public final class ElectraLook {

    /** Сколько секунд после разряда живёт густой клубок. */
    public static final double BALL_SECONDS = 0.75;
    /** Сколько секунд после клубка остаются длинные молнии. */
    public static final double TAIL_SECONDS = 0.5;
    public static final double TOTAL_SECONDS = BALL_SECONDS + TAIL_SECONDS;
    /** Как часто меняется рисунок нитей и мерцание света (кадров в секунду, как в референсе). */
    public static final double SLOTS_PER_SECOND = 30.0;

    private ElectraLook() {
    }

    private static double clamp01(double x) {
        return x < 0.0 ? 0.0 : x > 1.0 ? 1.0 : x;
    }

    private static double smooth(double x) {
        x = clamp01(x);
        return x * x * (3.0 - 2.0 * x);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * clamp01(t);
    }

    /** Псевдослучайное число 0..1 из трёх чисел (одинаковые входы дают одинаковый результат; для кадров анимации и тестов). */
    public static double rand(long seed, long a, long b) {
        return AnomalyNoise.rand(seed, a, b);
    }

    /** Номер кадра анимации (по {@link #SLOTS_PER_SECOND}) для момента {@code seconds}. */
    public static long slot(double seconds) {
        return (long) Math.floor(seconds * SLOTS_PER_SECOND);
    }

    /** Яркость нитей клубка {@code t} секунд после разряда: быстрый подъём, полка, затухание до нуля к концу клубка. */
    public static double ballEnvelope(double t) {
        if (t < 0.0 || t >= BALL_SECONDS) {
            return 0.0;
        }
        if (t < 0.04) {
            return smooth(t / 0.04);
        }
        if (t < 0.25) {
            return 1.0;
        }
        if (t < 0.6) {
            return lerp(1.0, 0.5, (t - 0.25) / 0.35);
        }
        return lerp(0.5, 0.0, (t - 0.6) / (BALL_SECONDS - 0.6));
    }

    /** Яркость длинных молний: держатся дольше клубка и гаснут к концу хвоста. */
    public static double boltEnvelope(double t) {
        if (t < 0.0 || t >= TOTAL_SECONDS) {
            return 0.0;
        }
        if (t < 0.04) {
            return smooth(t / 0.04);
        }
        if (t < 0.3) {
            return 1.0;
        }
        if (t < BALL_SECONDS) {
            return lerp(1.0, 0.5, (t - 0.3) / (BALL_SECONDS - 0.3));
        }
        return lerp(0.5, 0.0, (t - BALL_SECONDS) / TAIL_SECONDS);
    }

    /** Сила света, которым вспышки освещают окружение (без мерцания): сильная вспышка в начале, потом спад и долгое послесвечение. */
    public static double lightEnvelope(double t) {
        if (t < 0.0) {
            return 0.0;
        }
        if (t < 0.04) {
            return smooth(t / 0.04);
        }
        if (t < 0.3) {
            return lerp(1.0, 0.8, (t - 0.04) / 0.26);
        }
        if (t < BALL_SECONDS) {
            return lerp(0.8, 0.4, (t - 0.3) / (BALL_SECONDS - 0.3));
        }
        if (t < TOTAL_SECONDS) {
            return lerp(0.4, 0.12, (t - BALL_SECONDS) / TAIL_SECONDS);
        }
        return lerp(0.12, 0.0, (t - TOTAL_SECONDS) / 0.4);
    }

    /** Размер клубка в долях полного радиуса: сначала раздувается (1.25), потом оседает (0.8). */
    public static double ballScale(double t) {
        return lerp(1.25, 0.8, smooth(t / 0.6));
    }

    /** Сколько основных нитей в клубке в момент {@code t} для зоны радиуса {@code radius} (больше зона, больше нитей; к концу вдвое меньше). */
    public static int primaries(double t, int radius) {
        double base = 18.0 + 3.0 * Math.max(1, Math.min(8, radius));
        return Math.max(4, (int) Math.round(base * lerp(1.0, 0.45, t / BALL_SECONDS)));
    }

    /** Сколько длинных молний показывать в момент {@code t} (в кадре {@code slot}): три в первый удар, потом редкие, в хвосте две и одна. */
    public static int longBolts(double t, long seed, long slot) {
        if (t < 0.0 || t >= TOTAL_SECONDS) {
            return 0;
        }
        if (t < 0.2) {
            return 3;
        }
        if (t < BALL_SECONDS) {
            return rand(seed, slot, 11) < 0.3 ? 1 : 0;
        }
        return t < 1.0 ? 2 : 1;
    }

    /** Множитель мерцания света и нитей в кадре {@code slot}: обычно 0.55..1, иногда яркий всплеск до 1.8. Меняется рывком каждый кадр. */
    public static double flicker(long seed, long slot) {
        double v = 0.55 + 0.45 * rand(seed, slot, 1);
        if (rand(seed, slot, 2) < 0.16) {
            v *= 1.0 + 0.8 * rand(seed, slot, 3);
        }
        return v;
    }

    /**
     * Насколько применять рваное мерцание к свету с силой {@code lightBase}: слабый тихий свет (покой) не мерцает совсем, сильный (зарядка,
     * разряд) мерцает полностью, между ними плавный переход (без скачка на границе).
     */
    public static double flickerMix(double lightBase) {
        return smooth((lightBase - 0.12) / 0.25);
    }

    // ---------- молнии на земле (ElectraFloor)

    /** Яркость молний на земле {@code t} секунд после разряда: быстро появляются, держатся и гаснут к концу хвоста вместе с длинными молниями. */
    public static double floorGain(double t) {
        if (t < 0.0 || t >= TOTAL_SECONDS) {
            return 0.0;
        }
        if (t < 0.04) {
            return smooth(t / 0.04);
        }
        if (t < 0.4) {
            return 1.0;
        }
        if (t < BALL_SECONDS) {
            return lerp(1.0, 0.45, (t - 0.4) / (BALL_SECONDS - 0.4));
        }
        return lerp(0.45, 0.0, (t - BALL_SECONDS) / TAIL_SECONDS);
    }

    /** Какая доля каждой дуги по земле уже видна: за 0.2 с после разряда дуги разбегаются от мест удара до полной длины. */
    public static double floorReveal(double t) {
        return smooth(t / 0.2);
    }

    /** Сколько основных дуг по земле в момент {@code t} (больше зона, больше дуг; к концу клубка вдвое меньше, в хвосте несколько). */
    public static int floorArcs(double t, int radius) {
        double base = 7.0 + 2.0 * Math.max(1, Math.min(8, radius));
        if (t >= BALL_SECONDS) {
            return Math.max(3, (int) Math.round(base * 0.3));
        }
        return Math.max(3, (int) Math.round(base * lerp(1.0, 0.5, t / BALL_SECONDS)));
    }

    /** Сколько молний бьёт с высоты ядра в землю: в первый момент 2..4 (зависит от зоны), потом одна-две изредка. */
    public static int floorStrikes(double t, int radius, long seed, long slot) {
        if (t < 0.0 || t >= BALL_SECONDS) {
            return 0;
        }
        int first = 2 + Math.min(2, Math.max(0, radius - 1) / 3);
        if (t < 0.3) {
            return first;
        }
        return rand(seed, slot, 21) < 0.45 ? 1 : 0;
    }

    /** Сколько коротких дуг по земле при зарядке (растёт от одной до шести) и их длина в долях радиуса. */
    public static int floorChargeArcs(double charge) {
        double c = clamp01(charge);
        return 1 + (int) Math.floor(5.0 * c * c);
    }

    public static double floorChargeReach(double charge) {
        return 0.3 + 0.5 * clamp01(charge);
    }

    /** Доля ядра (сгусток света) при зарядке 0..1: разгорается и в конце уже почти полная. */
    public static double coreGlow(double charge) {
        double c = clamp01(charge);
        return 0.15 + 0.85 * c * c;
    }

    /** Свет зарядки (до мерцания): растёт от слабого до сильного. */
    public static double chargeLight(double charge) {
        double c = clamp01(charge);
        return 0.12 + 0.6 * c * c;
    }

    /**
     * Затемнение мира 0..1 (умножается на настройку): при зарядке нарастает до 0.6, при клубке полное, в хвосте и после плавно уходит
     * (так глаз привыкает к вспышке: всё вокруг темнеет, видна только подсветка).
     *
     * @param charge  доля зарядки 0..1 (0, если не заряжается)
     * @param blastT  секунд после разряда, или отрицательное, если разряда нет
     */
    public static double darkness(double charge, double blastT) {
        if (blastT >= 0.0) {
            if (blastT < BALL_SECONDS) {
                return 1.0;
            }
            return clamp01(1.0 - (blastT - BALL_SECONDS) / (TAIL_SECONDS + 0.6));
        }
        return 0.6 * smooth(charge);
    }
}
