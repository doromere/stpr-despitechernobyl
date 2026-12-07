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

    @Config.Name("sky")
    @Config.Comment("Своё небо (скайбокс из шести граней) вместо ванильного. Только в обычном мире (измерение 0). Подбирать на глаз можно командой /dcsky.")
    public static final Sky sky = new Sky();

    @Config.Name("ui")
    @Config.Comment("Внешний вид экранов мода (инвентарь и другие).")
    public static final Ui ui = new Ui();

    @Config.Name("itemAnim")
    @Config.Comment("Ролики применения предметов от первого лица (антирад и другие).")
    public static final ItemAnim itemAnim = new ItemAnim();

    @Config.Name("discord")
    @Config.Comment("Отображение игры STPR: Despite Chernobyl и статуса «Разрабатывает» в Discord Rich Presence.")
    public static final Discord discord = new Discord();

    public static class Discord {

        @Config.Comment("Показывать статус игры в локально запущенном Discord.")
        public boolean enabled = true;

        @Config.Comment("Application ID из Discord Developer Portal (discord.com/developers/applications). Имя приложения и иконка берутся из него.")
        public String applicationId = "1575105806624493631";

        @Config.Comment("Текст статуса под названием игры в Discord.")
        public String statusText = "Разрабатывает";

        @Config.Comment("Ключ загруженной иконки в Discord Developer Portal (Rich Presence -> Art Assets).")
        public String iconAssetKey = "game_icon";

        @Config.Comment("Подсказка при наведении на иконку в Discord.")
        public String iconTooltip = "STPR: Despite Chernobyl";
    }

    public static class ItemAnim {

        @Config.Comment("Показывать ролик в руках при применении предмета (если у предмета он есть).")
        public boolean enabled = true;

        @Config.Comment("Сила движения камеры из ролика: 1 как в ролике автора, 0 камера не двигается (если укачивает), до 2.")
        @Config.RangeDouble(min = 0.0, max = 2.0)
        public double cameraMotion = 1.0;
    }

    @Config.Name("weapon")
    @Config.Comment("Оружие в руках от первого лица: качество картинки.")
    public static final Weapon weapon = new Weapon();

    public static class Weapon {

        @Config.Comment("Сглаживание краёв оружия (MSAA): число выборок, 0 выключено, 4 по умолчанию, до 8. Уменьшите или выключите, если упала скорость кадров или видеокарта не поддерживает (тогда игра сама отключит сглаживание и напишет в журнал).")
        @Config.RangeInt(min = 0, max = 8)
        public int antialiasSamples = 4;

        @Config.Comment("Анизотропная фильтрация текстур оружия и ПДА (чётче под острым углом): 1 выключена, до 16. Выше чётче, нагрузка небольшая.")
        @Config.RangeInt(min = 1, max = 16)
        public int anisotropy = 8;
    }

    public static class Sky {

        @Config.Comment("Включить своё небо (скайбокс). По умолчанию выключено: автор пока разбирается со скайбоксами. Включить: true здесь или команда /dcsky on.")
        public boolean active = false;

        @Config.Comment("Какое небо: cloudy_3 (тёмная гроза), cloudy_4, cloudy_5 (светлее). Файлы граней: textures/sky/<имя>_<px|nx|py|ny|pz|nz>.png, см. tools/prepare_skybox.py.")
        public String name = "cloudy_5";

        @Config.Comment("Яркость неба днём (1 как в файле, меньше темнее).")
        @Config.RangeDouble(min = 0.0, max = 2.0)
        public double brightness = 1.0;

        @Config.Comment("Яркость неба ночью (0 чёрное, 1 как днём).")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double nightBrightness = 0.12;

        @Config.Comment("Скорость вращения облаков (1: оборот за 40 минут игрового времени, 0 стоят на месте).")
        @Config.RangeDouble(min = 0.0, max = 20.0)
        public double rotationSpeed = 1.0;

        @Config.Comment("Красить дальний туман в цвет горизонта неба (иначе туман ванильный и на фоне неба виден шов).")
        public boolean fogFromSky = true;

        @Config.Comment("Небо выброса на шейдере: живые багровые тучи, зарево, воронка и молнии-деревья (во втором предупреждении и в волне). Выключите, если видеокарта слабая или шейдеры не работают: тогда небо выброса берётся из картинки (emissionName).")
        public boolean emissionShader = true;

        @Config.Comment("Небо выброса: во втором предупреждении и в волне игра плавно меняет небо на это (даже если своё небо выключено), потом возвращает прежнее. Файлы граней: textures/sky/<имя>_<px|nx|py|ny|pz|nz>.png. Пока это заглушка (tools/gen_emission_sky.py), своё небо кладётся в art/sky/emission.dds и собирается tools/prepare_skybox.py. Пусто: небо выброса выключено.")
        public String emissionName = "emission";
    }

    public static class Ui {

        @Config.Comment("Шрифт наших экранов: inter (по умолчанию) или ibmplexmono. Меняется сразу, при следующем открытии экрана.")
        public String font = "inter";

        @Config.Comment("Показывать окно радиации справа на экране, когда вы в зоне заражения.")
        public boolean showRadiationHud = true;

        @Config.Comment("Искажение воздуха у аномалий (шейдер). Выключите, если мешает или падает скорость кадров, либо у вас моды с шейдерами.")
        public boolean anomalyDistortion = true;

        @Config.Comment("С какого расстояния (в блоках) видно искажение воздуха у аномалий.")
        @Config.RangeInt(min = 16, max = 256)
        public int anomalyDistance = 96;

        @Config.Comment("Затемнение мира при заряде и разряде «Электры»: 0 выключено, 1 сильно. В референсе всё вокруг тёмное и видна только подсветка от молний; днём без затемнения молнии выглядят блёклыми. Работает вместе с шейдерами аномалий (anomalyDistortion).")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double electraDarkening = 0.55;

        @Config.Comment("Свечение (bloom) вокруг молний «Электры». Немного нагружает видеокарту; выключите, если упала скорость кадров. Работает вместе с шейдерами аномалий (anomalyDistortion).")
        public boolean electraBloom = true;

        @Config.Comment("Показывать окно химии (токсичная зона) справа под окном радиации.")
        public boolean showToxicHud = true;

        @Config.Comment("Эффекты отравления на экране: зелёный оттенок, «таяние» картинки, виньетка. Выключите, если от них укачивает.")
        public boolean toxicEffects = true;

        @Config.Comment("Показывать окно пси-излучения (пси-поле) справа под окнами радиации и химии.")
        public boolean showPsiHud = true;

        @Config.Comment("Эффекты пси-излучения на экране: фиолетовый оттенок, двоение и дрожание картинки, виньетка. Выключите, если от них укачивает.")
        public boolean psiEffects = true;

        @Config.Comment("Показывать окно термо-заражения (горячая зона) справа под окнами радиации, химии и пси-излучения.")
        public boolean showThermalHud = true;

        @Config.Comment("Эффекты перегрева на экране: тёплый оттенок, жаркое марево, красная виньетка, слепящий налёт. Выключите, если от них укачивает.")
        public boolean thermalEffects = true;

        @Config.Comment("Красная пульсирующая виньетка по краям экрана при кровотечении (шейдер).")
        public boolean bleedingEffects = true;

        @Config.Comment("Показывать окно сообщений (уведомления об обмене, друзьях, отрядах, выбросе и другие) слева на экране.")
        public boolean showNotifications = true;

        @Config.Comment("Размер окна сообщений. 1.0 по умолчанию (экран 1080p, окно средней величины); больше значит крупнее.")
        @Config.RangeDouble(min = 0.5, max = 1.6)
        public double notificationScale = 1.0;

        @Config.Comment("Вспышки на удары выброса, далёкие молнии и затемнение экрана во время выброса. Выключите, если слепит.")
        public boolean emissionFlash = true;

        @Config.Comment("Тряска камеры во время выброса (постоянная лёгкая и толчок на каждый удар). Выключите, если от неё укачивает.")
        public boolean emissionShake = true;

        @Config.Comment("Эффекты лучевой болезни на экране: серый шум, виньетка, затемнение, покачивание, пульс. Выключите, если от них укачивает.")
        public boolean radiationEffects = true;

        @Config.Comment("Общая громкость звуков интерфейса и радиации (1.0 = как записано, 0 = выключено).")
        @Config.RangeDouble(min = 0.0, max = 2.0)
        public double soundVolume = 1.0;

        @Config.Comment("Лента подбора справа над панелью здоровья: «+ Бинт ×2» и «Нет места».")
        public boolean showPickupFeed = true;

        @Config.Comment("Строка с подсказками по клавишам внизу окон инвентаря и контейнера (R, ПКМ, Q, F).")
        public boolean showKeyHints = true;

        @Config.Comment("Фоновый треск счётчика в зоне заражения.")
        public boolean geigerSound = true;

        @Config.Comment("Звуки выброса: сирена предупреждений, гул волны, удары и конец (пока это заглушки, настоящие запишет автор).")
        public boolean emissionSound = true;

        @Config.Comment("Фоновый звук пси-зоны.")
        public boolean psiSound = true;

        @Config.Comment("Фоновый звук токсичной зоны (химия).")
        public boolean toxicSound = true;

        @Config.Comment("Размер окна радиации. 0.75 по умолчанию (экран 1080p); больше значит крупнее.")
        @Config.RangeDouble(min = 0.3, max = 1.5)
        public double radiationHudScale = 0.75;

        @Config.Comment("Панель здоровья и выносливости внизу слева вместо ванильных сердечек и еды.")
        public boolean showStatusHud = true;

        @Config.Comment("Сколько секторов в круговом меню быстрого применения (зажать C): от 5 до 8.")
        @Config.RangeInt(min = 5, max = 8)
        public int radialSlots = 6;

        @Config.Comment("С какой стороны экрана панель здоровья и выносливости: right (справа внизу, по умолчанию) или left (слева внизу).")
        public String statusHudSide = "right";

        @Config.Comment("Размер панели здоровья и выносливости. 0.7 по умолчанию (экран 1080p); больше значит крупнее.")
        @Config.RangeDouble(min = 0.3, max = 1.5)
        public double statusHudScale = 0.7;

        @Config.Comment("Общий масштаб всего HUD v3 (1.0 = как в макете 1920x1080; 1.3..1.6 = крупнее). Работает поверх авто-масштабирования; меняется в игре командой /dchud <число>.")
        @Config.RangeDouble(min = 0.5, max = 2.5)
        public double hudScale = 1.0;

        @Config.Comment("Автоматическое масштабирование HUD под разрешение экрана (720p, 1080p, 1440p, 4K, 16:10, 21:9, оконный режим). Переключается командой /dchud auto on|off.")
        public boolean autoScaleHud = true;

        @Config.Comment("Показывать верхний компас по центру экрана.")
        public boolean showCompass = true;

        @Config.Comment("Показывать панель 5 слотов быстрого доступа в левом нижнем углу.")
        public boolean showQuickSlots = true;

        @Config.Comment("Показывать радар / миникарту в правом верхнем углу.")
        public boolean showMinimap = true;

        @Config.Comment("Показывать блок отряда слева под трекером квестов (когда игрок в отряде или включён /dchud preview).")
        public boolean showSquadHud = true;

        @Config.Comment("Размер текста на наших экранах. 1.0 = как в макете, 1.3 и больше удобнее на маленьком окне или экране 4K.")
        @Config.RangeDouble(min = 0.6, max = 2.5)
        public double textScale = 1.2;
    }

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

        /** Вертикальное поле зрения камеры из Blender (pda_animations_60fps.glb), градусы. */
        public static final double DEFAULT_FOV = 58.72;
        /** Сдвиг ПДА по горизонтали в руках (метры, центрирует экран по прицелу). */
        public static final double DEFAULT_HAND_SHIFT_X = 0.012;
        /** Сдвиг ПДА по вертикали в руках (метры, опускает ниже линии прицела, чтобы не перекрывал обзор). */
        public static final double DEFAULT_HAND_SHIFT_Y = -0.085;
        /** Сдвиг ПДА по глубине в руках (метры; отрицательно = чуть дальше от глаз, компактнее). */
        public static final double DEFAULT_HAND_PULL = -0.075;
        /** Вертикальное поле зрения в режиме зума (приближение ПДА к глазам), градусы. */
        public static final double DEFAULT_ZOOM_FOV = 50.0;
        /** Доп. приближение ПДА по оси Z в зуме (метры; сама анимация уже приближает на +0.179 м). */
        public static final double DEFAULT_ZOOM_PULL = 0.0;
        /** Центрирование ПДА по горизонтали в режиме зума (метры, компенсирует -0.0226 м смещение модели). */
        public static final double DEFAULT_ZOOM_SHIFT_X = 0.023;
        /** Центрирование ПДА по вертикали в режиме зума (метры, компенсирует -0.0128 м смещение модели). */
        public static final double DEFAULT_ZOOM_SHIFT_Y = 0.013;
        /** Фоновая яркость по умолчанию: светлее, чем у ванильных предметов (0.4), иначе руки получаются тёмными. */
        public static final double DEFAULT_LIGHT_AMBIENT = 0.8;

        @Config.Comment("Включить 3D-ПДА (клавиша P достаёт и убирает, ПКМ приближает к глазам).")
        public boolean enabled = true;

        @Config.Comment("Скорость анимации: 1 = как нарисована (60 к/с).")
        @Config.RangeDouble(min = 0.1, max = 3.0)
        public double speed = 1.0;

        @Config.Comment("Вертикальное поле зрения ПДА в руках (градусы). 58.72 = как камера в Blender.")
        @Config.RangeDouble(min = 5.0, max = 90.0)
        public double fov = DEFAULT_FOV;

        @Config.Comment("Сдвиг ПДА по горизонтали в обычном режиме в руках (метры, вправо положительно).")
        @Config.RangeDouble(min = -0.25, max = 0.25)
        public double handShiftX = DEFAULT_HAND_SHIFT_X;

        @Config.Comment("Сдвиг ПДА по вертикали в обычном режиме в руках (метры, вниз отрицательно — чтобы не перекрывал прицел).")
        @Config.RangeDouble(min = -0.35, max = 0.25)
        public double handShiftY = DEFAULT_HAND_SHIFT_Y;

        @Config.Comment("Сдвиг ПДА по глубине в обычном режиме в руках (метры; отрицательно = дальше от глаз и компактнее).")
        @Config.RangeDouble(min = -0.35, max = 0.25)
        public double handPull = DEFAULT_HAND_PULL;

        @Config.Comment("Вертикальное поле зрения в режиме приближения (ПКМ), градусы. Меньше = крупнее экран.")
        @Config.RangeDouble(min = 20.0, max = 75.0)
        public double zoomFov = DEFAULT_ZOOM_FOV;

        @Config.Comment("Насколько приблизить ПДА к глазам в режиме зума (метры, 0 = как в Blender, 0.165 = удобно читать).")
        @Config.RangeDouble(min = -0.25, max = 0.35)
        public double zoomPull = DEFAULT_ZOOM_PULL;

        @Config.Comment("Сдвиг ПДА по горизонтали в режиме зума (метры, чтобы экран был строго по центру).")
        @Config.RangeDouble(min = -0.2, max = 0.2)
        public double zoomShiftX = DEFAULT_ZOOM_SHIFT_X;

        @Config.Comment("Сдвиг ПДА по вертикали в режиме зума (метры, чтобы экран был строго по центру).")
        @Config.RangeDouble(min = -0.2, max = 0.2)
        public double zoomShiftY = DEFAULT_ZOOM_SHIFT_Y;

        @Config.Comment("Сила инерции рук с ПДА (поворот мыши, стрейф, шаги, приземление): 1 = как задумано, 0 = выключена.")
        @Config.RangeDouble(min = 0.0, max = 2.0)
        public double inertia = 1.0;

        @Config.Comment("Фоновая яркость освещения рук и ПДА (0..1). 0.4 = как у ванильных предметов (темно), 0.8 = светлее.")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double lightAmbient = DEFAULT_LIGHT_AMBIENT;

        @Config.Comment("Включить GLSL-шейдеры ПДА (объём/блики корпуса по normal-карте и живое стекло/помехи 3D-экрана).")
        public boolean shaders = true;

        @Config.Comment("Сдвиг картинки по горизонтали (доля экрана, вправо положительно).")
        @Config.RangeDouble(min = -1.0, max = 1.0)
        public double shiftX = 0.0;

        @Config.Comment("Сдвиг картинки по вертикали (доля экрана, вверх положительно).")
        @Config.RangeDouble(min = -1.0, max = 1.0)
        public double shiftY = 0.0;
    }
}
