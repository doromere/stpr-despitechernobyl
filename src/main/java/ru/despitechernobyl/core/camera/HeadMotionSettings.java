package ru.despitechernobyl.core.camera;

/**
 * Настройки силы эффектов. 1.0 = «как задумано», 0 = эффект выключен.
 * Адаптер Minecraft заполняет их из конфига игрока.
 */
public final class HeadMotionSettings {

    /** Общий множитель для всех эффектов. */
    public double intensity = 1.0;
    /** Покачивание при ходьбе и беге. */
    public double walkBob = 1.0;
    /** Лёгкое вертикальное движение камеры вверх-вниз (в такт шагам и дыханию). */
    public double verticalBob = 1.0;
    /** «Дыхание» в покое. */
    public double breathing = 1.0;
    /** Наклон головы при движении боком. */
    public double strafeLean = 1.0;
    /** Наклон головы при поворотах. */
    public double turnLean = 1.0;
    /** Инерция (лёгкое отставание камеры) при поворотах. */
    public double turnInertia = 0.5;
    /** Удар при приземлении и толчок при прыжке. */
    public double landing = 1.0;
}
