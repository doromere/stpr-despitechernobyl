package ru.despitechernobyl.mc.config;

import net.minecraftforge.common.config.Config;
import ru.despitechernobyl.Reference;

/**
 * Клиентские настройки мода. Файл создаётся сам: config/despitechernobyl-client.cfg.
 * Менять можно в игре из главного меню: Mods > Despite Chernobyl > Config.
 * Эффекты камеры можно включать и выключать клавишей (по умолчанию F7).
 *
 * Правило Forge 1.12.2: в классе категории поля обычные (не static), а в корневом классе лежит один static-объект категории.
 */
@Config(modid = Reference.MOD_ID, name = Reference.MOD_ID + "-client")
public class ModConfig {

    @Config.Name("camera")
    @Config.Comment("Реалистичные движения камеры от первого лица (только визуально, прицел не меняется).")
    public static final Camera camera = new Camera();

    @Config.Name("pda")
    @Config.Comment("Анимация доставания ПДА (клавиша P). Положение сцены перед камерой подгоняется командой /dcpda.")
    public static final Pda pda = new Pda();

    public static class Camera {

        @Config.Comment("Включить эффекты камеры. Переключается клавишей (по умолчанию F7).")
        public boolean enabled = true;

        @Config.Comment("Общая сила всех эффектов. 1.0 = как задумано, 0 = выключено.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double intensity = 1.0;

        @Config.Comment("Покачивание при ходьбе и беге.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double walkBob = 1.0;

        @Config.Comment("Лёгкое вертикальное движение камеры вверх-вниз в такт шагам и дыханию.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double verticalBob = 1.0;

        @Config.Comment("Лёгкое «дыхание», когда стоите на месте (еле заметное).")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double breathing = 1.0;

        @Config.Comment("Наклон головы при движении боком.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double strafeLean = 0.3;

        @Config.Comment("Наклон головы при поворотах.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double turnLean = 0.3;

        @Config.Comment("Инерция камеры при поворотах (камера чуть отстаёт). 0 = выключено, лучше для прицеливания.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double turnInertia = 0.0;

        @Config.Comment("Удар при приземлении и толчок при прыжке.")
        @Config.RangeDouble(min = 0.0, max = 3.0)
        public double landing = 0.5;

        @Config.Comment("Гасить стандартное покачивание Minecraft, пока включены наши эффекты (иначе они складываются). Настройку игры «Покачивание камеры» мы не меняем.")
        public boolean disableVanillaBobbing = true;
    }

    public static class Pda {

        public static final double DEFAULT_OFFSET_Y = -0.55;
        public static final double DEFAULT_OFFSET_Z = -0.20;
        public static final double DEFAULT_ROT_X = 15.0;
        public static final double DEFAULT_SCALE = 0.30;

        @Config.Comment("Включить анимацию ПДА (клавиша P достаёт и убирает).")
        public boolean enabled = true;

        @Config.Comment("Скорость анимации: 1 = как нарисована.")
        @Config.RangeDouble(min = 0.1, max = 3.0)
        public double speed = 1.0;

        @Config.Comment("Масштаб сцены.")
        @Config.RangeDouble(min = 0.02, max = 5.0)
        public double scale = DEFAULT_SCALE;

        @Config.Comment("Сдвиг сцены от глаза: вправо (блоки).")
        @Config.RangeDouble(min = -5.0, max = 5.0)
        public double offsetX = 0.0;

        @Config.Comment("Сдвиг сцены от глаза: вверх (блоки).")
        @Config.RangeDouble(min = -5.0, max = 5.0)
        public double offsetY = DEFAULT_OFFSET_Y;

        @Config.Comment("Сдвиг сцены от глаза: вперёд это отрицательные значения (блоки).")
        @Config.RangeDouble(min = -5.0, max = 5.0)
        public double offsetZ = DEFAULT_OFFSET_Z;

        @Config.Comment("Поворот сцены вокруг оси X (градусы).")
        @Config.RangeDouble(min = -180.0, max = 180.0)
        public double rotX = DEFAULT_ROT_X;

        @Config.Comment("Поворот сцены вокруг оси Y (градусы).")
        @Config.RangeDouble(min = -180.0, max = 180.0)
        public double rotY = 0.0;

        @Config.Comment("Поворот сцены вокруг оси Z (градусы).")
        @Config.RangeDouble(min = -180.0, max = 180.0)
        public double rotZ = 0.0;
    }
}
