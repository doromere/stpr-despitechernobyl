package ru.despitechernobyl.core.camera;

/**
 * Что делает игрок в этот тик. Заполняется адаптером Minecraft и передаётся модели.
 * Единицы: блоки за тик, градусы за тик (20 тиков = 1 секунда).
 */
public final class HeadMotionInput {

    /** false: летит, плывёт, едет, спит и т.д. Эффекты плавно гаснут. */
    public boolean active = true;
    public boolean onGround = true;
    public boolean sprinting;
    public boolean sneaking;
    /** Скорость по горизонтали. */
    public double horizontalSpeed;
    /** Скорость боком относительно взгляда: больше 0 это вправо. */
    public double strafeSpeed;
    /** Вертикальная скорость: меньше 0 это падение. */
    public double verticalVelocity;
    /** Поворот камеры по горизонтали за тик: больше 0 это вправо. */
    public double yawDelta;
    /** Поворот камеры по вертикали за тик: больше 0 это вниз. */
    public double pitchDelta;
}
