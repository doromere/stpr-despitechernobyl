package ru.despitechernobyl.core.camera;

/**
 * Модель движений головы от первого лица. Это правила (ядро), без Minecraft:
 * на вход приходит {@link HeadMotionInput}, на выходе {@link CameraOffset}.
 * Вызывать надо ровно один раз за игровой тик (20 раз в секунду).
 *
 * Из чего складывается картинка:
 *  - ходьба: покачивание в такт шагам (частота зависит от пройденного пути);
 *  - покой: медленное «дыхание»;
 *  - движение боком: наклон головы в сторону движения;
 *  - поворот: наклон в сторону поворота и лёгкое отставание камеры (инерция);
 *  - приземление: «удар» вниз, затухающий пружиной; прыжок: короткий толчок вверх.
 */
public final class HeadMotionModel {

    /** Скорость обычной ходьбы в Minecraft, блоков за тик (около 4,3 блока в секунду). */
    public static final double WALK_SPEED = 0.216;
    /** Один полный цикл покачивания (левый и правый шаг) на этом расстоянии, блоков. */
    private static final double STRIDE_BLOCKS = 3.3;
    private static final double STRIDE_RAD_PER_BLOCK = 2.0 * Math.PI / STRIDE_BLOCKS;
    /** Период дыхания, тиков (4 секунды). */
    private static final double BREATH_PERIOD_TICKS = 80.0;
    /**
     * Фазу дыхания сбрасываем не на 2π, а на 32π. Составляющие дыхания идут с множителями 1, 1/2 и 3/8,
     * и только на 32π все три делают целое число оборотов (32π, 16π, 12π). При сбросе на 2π синусы
     * с дробными множителями «прыгали» бы каждые 4 секунды (видно как лёгкое вздёргивание камеры).
     */
    private static final double BREATH_WRAP = 32.0 * Math.PI;

    /** Жёсткие пределы итоговой поправки, градусов: камера не должна «ломать» прицеливание. */
    public static final float MAX_PITCH = 4.5f;
    public static final float MAX_YAW = 3.5f;
    public static final float MAX_ROLL = 6.0f;
    /** Предел вертикального смещения камеры, блоков. */
    public static final float MAX_DOWN = 0.05f;

    // Пружина приземления: период колебаний 14 тиков, затухание 0,45.
    private static final double SPRING_OMEGA = 2.0 * Math.PI / 14.0;
    private static final double SPRING_DAMPING = 0.45;
    private static final double MIN_FALL_SPEED = 0.2;
    /** Сколько тиков надо провести в воздухе, чтобы приземление считалось: отсекает шум на ступеньках и плитах. */
    private static final int MIN_AIRBORNE_TICKS = 3;

    private double stridePhase;
    private double breathPhase;
    private double speedSmoothed;
    private double idleBlend = 1.0;
    private double strafeSmoothed;
    private double yawRateSmoothed;
    private double pitchRateSmoothed;
    private double landingPos;
    private double landingVel;
    private boolean wasOnGround = true;
    private int airborneTicks;
    private double lastVerticalVelocity;

    /** Сбрасывает всё состояние (вход в мир, смерть, выключение эффекта). */
    public void reset() {
        stridePhase = 0;
        breathPhase = 0;
        speedSmoothed = 0;
        idleBlend = 1.0;
        strafeSmoothed = 0;
        yawRateSmoothed = 0;
        pitchRateSmoothed = 0;
        landingPos = 0;
        landingVel = 0;
        wasOnGround = true;
        airborneTicks = 0;
        lastVerticalVelocity = 0;
    }

    public CameraOffset tick(HeadMotionInput in, HeadMotionSettings s) {
        if (!isFinite(in.horizontalSpeed) || !isFinite(in.strafeSpeed) || !isFinite(in.verticalVelocity)
                || !isFinite(in.yawDelta) || !isFinite(in.pitchDelta)) {
            reset();
            return CameraOffset.ZERO;
        }

        final double k = clamp(s.intensity, 0.0, 5.0);
        final boolean grounded = in.active && in.onGround;

        // --- Сглаженные величины ---
        double walkSpeed = grounded ? Math.min(in.horizontalSpeed, 1.0) : 0.0;
        double speedTarget = clamp(walkSpeed / WALK_SPEED, 0.0, 2.0);
        speedSmoothed += (speedTarget - speedSmoothed) * 0.25;

        double strafeTarget = in.active ? clamp(in.strafeSpeed / WALK_SPEED, -1.5, 1.5) : 0.0;
        strafeSmoothed += (strafeTarget - strafeSmoothed) * 0.20;

        double yawRate = in.active ? clamp(in.yawDelta, -45.0, 45.0) : 0.0;
        double pitchRate = in.active ? clamp(in.pitchDelta, -45.0, 45.0) : 0.0;
        yawRateSmoothed += (yawRate - yawRateSmoothed) * 0.30;
        pitchRateSmoothed += (pitchRate - pitchRateSmoothed) * 0.30;

        double idleTarget = grounded ? (1.0 - Math.min(speedSmoothed, 1.0)) : 0.0;
        idleBlend += (idleTarget - idleBlend) * 0.10;

        // --- Фазы ---
        stridePhase = wrap(stridePhase + walkSpeed * STRIDE_RAD_PER_BLOCK, 2.0 * Math.PI);
        breathPhase = wrap(breathPhase + 2.0 * Math.PI / BREATH_PERIOD_TICKS, BREATH_WRAP);

        double pitch = 0;
        double yaw = 0;
        double roll = 0;
        double down = 0;

        // --- Ходьба ---
        double stateFactor = in.sneaking ? 0.5 : (in.sprinting ? 1.15 : 1.0);
        double walk = s.walkBob * k * Math.min(speedSmoothed, 1.6) * stateFactor;
        pitch += walk * (0.40 * Math.sin(2.0 * stridePhase) + 0.10 * Math.sin(stridePhase));
        yaw += walk * 0.30 * Math.sin(stridePhase);
        roll += walk * 0.50 * Math.sin(stridePhase + 0.6);
        // Камера опускается в момент шага (вместе с наклоном вперёд), дважды за цикл.
        down += s.verticalBob * walk * 0.015 * Math.sin(2.0 * stridePhase);

        // --- Дыхание ---
        double breath = s.breathing * k * idleBlend;
        pitch += breath * 0.14 * Math.sin(breathPhase);
        roll += breath * 0.10 * Math.sin(breathPhase * 0.5 + 1.3);
        yaw += breath * 0.06 * Math.sin(breathPhase * 0.375 + 0.4);
        down += s.verticalBob * breath * 0.004 * Math.sin(breathPhase);

        // --- Наклон при движении боком ---
        roll += s.strafeLean * k * strafeSmoothed * 1.2;

        // --- Поворот: наклон в сторону поворота и инерция (камера чуть отстаёт) ---
        roll += s.turnLean * k * clamp(yawRateSmoothed * 0.12, -1.5, 1.5);
        yaw -= clamp(yawRateSmoothed * s.turnInertia * k * 0.35, -2.0, 2.0);
        pitch -= clamp(pitchRateSmoothed * s.turnInertia * k * 0.30, -1.5, 1.5);

        // --- Приземление и прыжок ---
        if (in.active) {
            if (in.onGround && !wasOnGround && airborneTicks >= MIN_AIRBORNE_TICKS
                    && lastVerticalVelocity < -MIN_FALL_SPEED) {
                double impulse = (-lastVerticalVelocity - MIN_FALL_SPEED) * 6.0;
                landingVel += Math.min(impulse, 4.2) * s.landing;
            } else if (!in.onGround && wasOnGround && in.verticalVelocity > 0.1) {
                landingVel -= 0.8 * s.landing;
            }
        }
        landingVel += -SPRING_OMEGA * SPRING_OMEGA * landingPos - 2.0 * SPRING_DAMPING * SPRING_OMEGA * landingVel;
        landingPos += landingVel;
        pitch += landingPos * k;

        airborneTicks = in.onGround ? 0 : airborneTicks + 1;
        wasOnGround = in.onGround;
        lastVerticalVelocity = in.verticalVelocity;

        if (!isFinite(pitch) || !isFinite(yaw) || !isFinite(roll) || !isFinite(down)) {
            reset();
            return CameraOffset.ZERO;
        }
        return new CameraOffset(
                (float) clamp(pitch, -MAX_PITCH, MAX_PITCH),
                (float) clamp(yaw, -MAX_YAW, MAX_YAW),
                (float) clamp(roll, -MAX_ROLL, MAX_ROLL),
                (float) clamp(down, -MAX_DOWN, MAX_DOWN));
    }

    /** Приводит фазу к диапазону [0, period). Все множители фазы в формулах должны делать целое число оборотов за period. */
    private static double wrap(double phase, double period) {
        return phase >= period ? phase - period * Math.floor(phase / period) : phase;
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }
}
