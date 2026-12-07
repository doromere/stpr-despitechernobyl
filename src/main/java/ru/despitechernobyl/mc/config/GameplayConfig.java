package ru.despitechernobyl.mc.config;

import net.minecraftforge.common.config.Config;
import ru.despitechernobyl.Reference;

/**
 * Игровой баланс, который можно менять без правки кода: файл config/despitechernobyl-gameplay.cfg
 * (или в игре: Mods > Despite Chernobyl > Config). Изменения подхватываются при сохранении настроек.
 * Одиночная игра: числа читает встроенный сервер из этого же файла.
 *
 * Правило Forge 1.12.2: в классе категории поля обычные (не static), а в корневом классе лежит один static-объект категории.
 */
@Config(modid = Reference.MOD_ID, name = Reference.MOD_ID + "-gameplay")
public class GameplayConfig {

    @Config.Name("stamina")
    @Config.Comment("Выносливость: сколько тратит бег и как быстро она возвращается.")
    public static final Stamina stamina = new Stamina();

    @Config.Name("radiation")
    @Config.Comment("Лучевая болезнь: урон от смертельной дозы.")
    public static final Radiation radiation = new Radiation();

    @Config.Name("death")
    @Config.Comment("Что теряется при смерти: расходуемые предметы из сетки (аптечки, еда, лут). Личные (надетое, броня, оружие, пометка personal в items.json) остаются.")
    public static final Death death = new Death();

    @Config.Name("toxic")
    @Config.Comment("Отравление химией (токсичные зоны): урон от высоких доз.")
    public static final Toxic toxic = new Toxic();

    @Config.Name("psi")
    @Config.Comment("Пси-излучение (пси-зоны): урон от высоких доз.")
    public static final Psi psi = new Psi();

    @Config.Name("thermal")
    @Config.Comment("Термическое заражение (горячие зоны, перегрев): урон от высоких доз.")
    public static final Thermal thermal = new Thermal();

    @Config.Name("emission")
    @Config.Comment("Выброс: покой, предупреждения, три стадии волны и сила ударов. Включается командой /dc emission on (по умолчанию выключен). Проект и числа: docs/30-emission-design.md.")
    public static final Emission emission = new Emission();

    @Config.Name("wear")
    @Config.Comment("Износ брони: состояние предметов в процентах (броня защищает пропорционально состоянию, сломанная остаётся на 0% и чинится на верстаке).")
    public static final Wear wear = new Wear();

    @Config.Name("anomaly")
    @Config.Comment("Аномалии: «Трамплин» (подбрасывает вверх), «Воронка» (втягивает), «Электра» (бьёт током), «Жарка» (жжёт огнём).")
    public static final Anomaly anomaly = new Anomaly();

    @Config.Name("artifacts")
    @Config.Comment("Артефакты: появление в аномалиях после выброса. Какие артефакты, их свойства и где появляются: assets/despitechernobyl/artifacts.json. Проект: docs/33-artifacts-design.md.")
    public static final Artifacts artifacts = new Artifacts();

    @Config.Name("stash")
    @Config.Comment("Официальный личный схрон на базах: общий для всех официальных схронов игрока, предел по весу (по умолчанию 450 кг) и число строк сетки (по 9 клеток).")
    public static final Stash stash = new Stash();

    @Config.Name("bleeding")
    @Config.Comment("Кровотечение (шкала 0..100%): шанс от физических ударов, самозаживление по уровням и потеря здоровья.")
    public static final Bleeding bleeding = new Bleeding();

    public static class Bleeding {

        @Config.Comment("Включена ли механика кровотечения.")
        public boolean enabled = true;

        @Config.Comment("Базовый шанс (0..1) получить кровотечение при физическом ударе (до учёта урона, артефактов и брони).")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double baseHitChance = 0.25;

        @Config.Comment("Дополнительный шанс кровотечения за каждую 1 единицу полученного физического урона.")
        @Config.RangeDouble(min = 0.0, max = 0.5)
        public double chancePerDamage = 0.04;

        @Config.Comment("Минимальный физический урон (в ед. здоровья Minecraft), способный вызвать кровотечение.")
        @Config.RangeDouble(min = 0.0, max = 20.0)
        public double minPhysicalDamage = 1.0;

        @Config.Comment("Сколько % кровотечения добавляется за 1 единицу физического урона (до снижения защитой брони).")
        @Config.RangeDouble(min = 0.5, max = 30.0)
        public double amountPerDamage = 4.5;

        @Config.Comment("Скорость самозаживления слабого кровотечения (1..35%), % в секунду.")
        @Config.RangeDouble(min = 0.0, max = 20.0)
        public double lightDecayPerSecond = 1.1;

        @Config.Comment("Скорость самозаживления среднего кровотечения (36..70%), % в секунду.")
        @Config.RangeDouble(min = 0.0, max = 20.0)
        public double mediumDecayPerSecond = 0.25;

        @Config.Comment("Скорость самозаживления сильного кровотечения (71..100%), % в секунду.")
        @Config.RangeDouble(min = 0.0, max = 20.0)
        public double heavyDecayPerSecond = 0.05;

        @Config.Comment("Потеря здоровья в секунду при слабом кровотечении (2 = одно сердечко).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double lightDamagePerSecond = 0.20;

        @Config.Comment("Потеря здоровья в секунду при среднем кровотечении.")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double mediumDamagePerSecond = 0.50;

        @Config.Comment("Потеря здоровья в секунду при сильном кровотечении.")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double heavyDamagePerSecond = 1.00;

        @Config.Comment("Общий множитель урона от кровотечения (1.0 по умолчанию).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double damageScale = 1.0;
    }

    public static class Stash {

        @Config.Comment("Максимальный суммарный вес предметов в официальном личном схроне игрока, кг.")
        @Config.RangeDouble(min = 10.0, max = 10000.0)
        public double maxWeightKg = 450.0;

        @Config.Comment("Число строк в сетке личного схрона (при ширине 9 клеток; 36 строк = 324 клетки).")
        @Config.RangeInt(min = 8, max = 64)
        public int gridRows = 36;
    }

    public static class Artifacts {

        @Config.Comment("Появляются ли артефакты в аномалиях после выброса. false: не появляются (команды /dc artifact spawn и batch всё равно работают).")
        public boolean spawnAfterEmission = true;

        @Config.Comment("Шанс в каждой попытке: у каждой аномалии до maxPerAnomaly попыток, в каждой с таким шансом появится артефакт (0.3: в среднем 1.2 артефакта на аномалию при четырёх попытках). Артефакт подходит к виду аномалии (у жгучего пуха свои, у жарки свои).")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double spawnChance = 0.3;

        @Config.Comment("Сколько артефактов максимум у одной аномалии за выброс (решение автора: 4).")
        @Config.RangeInt(min = 1, max = 16)
        public int maxPerAnomaly = 4;

        @Config.Comment("Сколько артефактов может появиться за один выброс во всём мире (чтобы мир не заваливало).")
        @Config.RangeInt(min = 0, max = 500)
        public int maxPerEmission = 24;

        @Config.Comment("Артефакты появляются не сразу после выброса: самая короткая задержка, минут.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double delayMinMinutes = 5.0;

        @Config.Comment("Самая длинная задержка появления артефакта после выброса, минут (у каждого артефакта своя, случайная между короткой и длинной).")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double delayMaxMinutes = 45.0;

        @Config.Comment("За сколько минут до следующего выброса (до его первого предупреждения) неподобранные артефакты исчезают (решение автора: за час).")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double vanishBeforeEmissionMinutes = 60.0;

        @Config.Comment("Убирать ли неподобранные артефакты, когда выходит срок или начинается новая партия. false: лежат, пока их не подберут. Берётся то, что лежит в загруженных частях мира; в выгруженных исчезнут при загрузке, когда срок уже вышел.")
        public boolean clearUnclaimed = true;

        @Config.Comment("Изнашиваются ли изученные артефакты на поясе при выполнении своих задач (защита, вывод радиации, лечение, вес, скорость, выносливость).")
        public boolean wearEnabled = true;

        @Config.Comment("Множитель скорости износа изученных артефактов на поясе (1.0 = очень медленно, 0 = не изнашиваются, 2.0 = вдвое быстрее).")
        @Config.RangeDouble(min = 0.0, max = 50.0)
        public double wearScale = 1.0;
    }

    public static class Wear {

        @Config.Comment("Изнашивается ли надетая броня от урона. false: состояние не меняется (удобно для проверок).")
        public boolean enabled = true;

        @Config.Comment("Сколько процентов состояния теряет надетая броня на каждую единицу полученного урона (2 единицы это одно сердечко). 1.5: удар на 5 единиц стоит около 7.5%. Радиация, химия, пси и падение броню не изнашивают.")
        @Config.RangeDouble(min = 0.0, max = 50.0)
        public double percentPerDamage = 1.5;
    }

    public static class Anomaly {

        @Config.Comment("Скорость подброса трамплина вверх (блоков за тик): 1.0 это примерно 8 блоков высоты, 1.15 около 10, 1.4 около 17.")
        @Config.RangeDouble(min = 0.1, max = 3.0)
        public double springboardLaunchSpeed = 1.15;

        @Config.Comment("Прямой урон от самого трамплина в единицах здоровья (2 это одно сердечко); отдельно игрок получает урон от падения. 0 = только падение.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double springboardDamage = 4.0;

        @Config.Comment("Перезарядка трамплина после срабатывания, секунд.")
        @Config.RangeDouble(min = 0.2, max = 120.0)
        public double springboardCooldownSeconds = 2.0;

        @Config.Comment("«Воронка»: сколько секунд она заряжается после срабатывания (в S.T.A.L.K.E.R. около 2.5) и тянет всё к центру, потом разряжается.")
        @Config.RangeDouble(min = 0.5, max = 20.0)
        public double vortexChargeSeconds = 2.5;

        @Config.Comment("«Воронка»: перезарядка после разряда, секунд.")
        @Config.RangeDouble(min = 0.5, max = 120.0)
        public double vortexCooldownSeconds = 6.0;

        @Config.Comment("«Воронка»: сила втягивания (прибавка скорости за тик). 0.1 слабо тянет, от краёв легко убежать; 0.2 затягивает с края за время зарядки, но убежать бегом сразу ещё можно; 0.35 затягивает почти наверняка.")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double vortexPullStrength = 0.2;

        @Config.Comment("«Воронка»: радиус втягивания в радиусах зоны срабатывания (3 блока зоны и множитель 2 это 6 блоков втягивания, не больше 16).")
        @Config.RangeDouble(min = 1.0, max = 6.0)
        public double vortexPullRadiusScale = 2.0;

        @Config.Comment("«Воронка»: радиус смертельного ядра в центре, блоков (не больше радиуса зоны).")
        @Config.RangeDouble(min = 0.5, max = 8.0)
        public double vortexCoreRadius = 1.5;

        @Config.Comment("«Воронка»: урон игроку в ядре при разряде в единицах здоровья (20 это всё здоровье). Упрощённо, как в играх: игрок может выжить. Броня не защищает.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double vortexPlayerDamage = 16.0;

        @Config.Comment("«Воронка»: урон мобам и животным в ядре (по умолчанию их разрывает сразу).")
        @Config.RangeDouble(min = 0.0, max = 100000.0)
        public double vortexMobDamage = 1000.0;

        @Config.Comment("«Электра»: сколько секунд она заряжается (потрескивает искрами) после срабатывания, прежде чем ударить.")
        @Config.RangeDouble(min = 0.2, max = 20.0)
        public double electraChargeSeconds = 1.0;

        @Config.Comment("«Электра»: перезарядка после разряда, секунд. Пока в зоне кто-то стоит, она бьёт снова после перезарядки.")
        @Config.RangeDouble(min = 0.5, max = 120.0)
        public double electraCooldownSeconds = 3.0;

        @Config.Comment("«Электра»: урон разряда в единицах здоровья без защиты (20 это всё здоровье игрока). Обычная броня не спасает, урон режет только защита от электричества.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double electraDamage = 12.0;

        @Config.Comment("«Электра»: уровень опасности 1..5. Рейтинг защиты от электричества «уровень × 100» гасит разряд целиком (3: нужно 300), меньший рейтинг гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int electraLevel = 3;

        @Config.Comment("«Жарка»: сколько секунд она разогревается после срабатывания (земля краснеет, воздух дрожит), прежде чем выбросить пламя.")
        @Config.RangeDouble(min = 0.1, max = 20.0)
        public double fryChargeSeconds = 0.6;

        @Config.Comment("«Жарка»: сколько секунд столб пламени горит в полную силу и бьёт огнём после выброса.")
        @Config.RangeDouble(min = 0.2, max = 60.0)
        public double fryFlameSeconds = 4.0;

        @Config.Comment("«Жарка»: сколько секунд пламя потом угасает (становится ниже и слабее, удары слабеют до нуля).")
        @Config.RangeDouble(min = 0.2, max = 60.0)
        public double fryFadeSeconds = 2.5;

        @Config.Comment("«Жарка»: перезарядка после горения, секунд. Пока в зоне кто-то стоит, она сработает снова.")
        @Config.RangeDouble(min = 0.5, max = 120.0)
        public double fryCooldownSeconds = 4.0;

        @Config.Comment("«Жарка»: общий урон огня за всё время горения и угасания без защиты в единицах здоровья (20 это всё здоровье игрока). Делится на удары каждые 5 тиков, при угасании удары слабеют. Обычная броня не спасает, урон режет только защита от жара.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double fryDamage = 10.0;

        @Config.Comment("«Жарка»: сколько секунд горит тот, кого она подожгла, без защиты. Защита от жара сокращает время, полная защита не даёт загореться.")
        @Config.RangeDouble(min = 0.0, max = 60.0)
        public double fryBurnSeconds = 4.0;

        @Config.Comment("«Жарка»: уровень опасности 1..5. Рейтинг защиты от жара «уровень × 100» гасит огонь целиком (3: нужно 300), меньший рейтинг гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int fryLevel = 3;

        @Config.Comment("«Карусель»: сколько секунд она затягивает после срабатывания, прежде чем схватить. Затягивание начинается едва заметно и нарастает: пока оно слабое, можно выйти из зоны; в конце уйти уже нельзя. Схватит только тех, кто останется в зоне.")
        @Config.RangeDouble(min = 0.5, max = 20.0)
        public double whirlPullSeconds = 4.0;

        @Config.Comment("«Карусель»: сила затягивания (1 это по умолчанию; меньше слабее, больше сильнее).")
        @Config.RangeDouble(min = 0.1, max = 5.0)
        public double whirlPullStrength = 1.0;

        @Config.Comment("«Карусель»: сколько секунд она поднимает и крутит всех в зоне, прежде чем швырнуть наружу.")
        @Config.RangeDouble(min = 1.0, max = 30.0)
        public double whirlSpinSeconds = 5.5;

        @Config.Comment("«Карусель»: перезарядка после броска, секунд. Если в зоне кто-то остался, она сработает снова.")
        @Config.RangeDouble(min = 0.5, max = 120.0)
        public double whirlCooldownSeconds = 8.0;

        @Config.Comment("«Карусель»: общий урон тому, кого она крутила от начала до броска, в единицах здоровья (20 это всё здоровье игрока). 40% достаётся от кручения (понемногу), остальное от броска. Обычная броня не спасает.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double whirlDamage = 12.0;

        @Config.Comment("«Карусель»: скорость броска наружу, блоков за тик (0.8 это около 10 блоков полёта).")
        @Config.RangeDouble(min = 0.1, max = 3.0)
        public double whirlThrowSpeed = 0.8;

        @Config.Comment("«Карусель»: на какую высоту над маркером она поднимает кружащихся, блоков.")
        @Config.RangeDouble(min = 0.5, max = 3.3)
        public double whirlLiftHeight = 2.2;

        @Config.Comment("«Кисель»: урон жёлтой лужи в секунду без защиты, единиц здоровья (20 это всё здоровье игрока). Бьёт каждые полсекунды, пока стоишь внутри. Обычная броня не спасает, урон режет только защита от химии.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double kisselDamage = 2.0;

        @Config.Comment("«Кисель» бирюзовый: урон в секунду без защиты (сильнее жёлтого).")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double kisselCyanDamage = 4.5;

        @Config.Comment("«Кисель»: уровень опасности жёлтой лужи 1..5. Рейтинг защиты от химии «уровень × 100» гасит урон целиком (гермокостюм 200 закрывает уровни 1 и 2), меньший гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int kisselLevel = 2;

        @Config.Comment("«Кисель» бирюзовый: уровень опасности (по умолчанию 4: гермокостюма с рейтингом 200 хватает лишь наполовину).")
        @Config.RangeInt(min = 1, max = 5)
        public int kisselCyanLevel = 4;

        @Config.Comment("«Жгучий пух»: урон в секунду тому, кто касается свисающего пуха, без защиты, единиц здоровья (20 это всё здоровье игрока). Жжёт каждые 5 тиков, пока касаешься. Это самая лёгкая аномалия, поэтому урон небольшой. Не поджигает. Обычная броня не спасает, урон режет только защита от жара.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double fuzzDamage = 3.0;

        @Config.Comment("«Жгучий пух»: уровень опасности 1..5. Рейтинг защиты от жара «уровень × 100» гасит урон целиком (1: хватает рейтинга 100), меньший гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int fuzzLevel = 1;

        @Config.Comment("«Жгучий пух»: наибольшая длина свисающего пуха, блоков. Пух свисает от маркера (его ставят на потолок) вниз до пола, но не длиннее этого. Длину считает сервер раз в секунду.")
        @Config.RangeInt(min = 1, max = 12)
        public int fuzzMaxLength = 6;

        @Config.Comment("«Плазма»: урон в секунду тому, кто в зоне, без защиты, единиц здоровья (20 это всё здоровье игрока). Шар бьёт молнией каждые полсекунды, пока в зоне кто-то есть. Заметно сильнее «Электры». Обычная броня не спасает, урон режет только защита от электричества.")
        @Config.RangeDouble(min = 0.0, max = 200.0)
        public double plasmaDamage = 8.0;

        @Config.Comment("«Плазма»: уровень опасности 1..5. Рейтинг защиты от электричества «уровень × 100» гасит урон целиком (по умолчанию 4: нужен рейтинг 400), меньший гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int plasmaLevel = 4;

        @Config.Comment("«Пространственный пузырь»: сколько секунд заряжается вошедший (шар белеет и сжимается), прежде чем его перенесёт на выход. Можно успеть выйти из шара и отменить перенос.")
        @Config.RangeDouble(min = 0.1, max = 10.0)
        public double bubbleDelaySeconds = 1.2;

        @Config.Comment("«Пространственный пузырь»: переносит ли он мобов (по умолчанию только игроков).")
        public boolean bubbleAffectMobs = false;

        @Config.Comment("«Маятник»: урон одного удара волны тому, кто под неё попал, без защиты, единиц здоровья (20 это всё здоровье игрока). Обычная броня не спасает, защиты от такого урона нет.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double pendulumDamage = 6.0;

        @Config.Comment("«Маятник»: период качания волны туда-обратно, секунд. Чем он больше, тем медленнее волна и тем легче проходить (по умолчанию 8: на полосе 12 блоков волна в самом быстром месте медленнее бегущего игрока).")
        @Config.RangeDouble(min = 1.0, max = 60.0)
        public double pendulumPeriodSeconds = 8.0;

        @Config.Comment("«Маятник»: сила отбрасывания вдоль движения волны (блоков в тик скорости). 0 отключает отбрасывание.")
        @Config.RangeDouble(min = 0.0, max = 5.0)
        public double pendulumKnock = 1.2;

        @Config.Comment("«Пар»: сколько секунд набирается давление после срабатывания (шипение, белая дымка у земли), прежде чем пар выбросит струю.")
        @Config.RangeDouble(min = 0.1, max = 20.0)
        public double steamChargeSeconds = 0.8;

        @Config.Comment("«Пар»: сколько секунд струя бьёт в полную силу.")
        @Config.RangeDouble(min = 0.2, max = 60.0)
        public double steamBurstSeconds = 3.5;

        @Config.Comment("«Пар»: сколько секунд потом струя ослабевает (ниже и слабее, удары слабеют до нуля).")
        @Config.RangeDouble(min = 0.2, max = 60.0)
        public double steamFadeSeconds = 2.5;

        @Config.Comment("«Пар»: перезарядка после струи, секунд. Пока в зоне кто-то стоит, пар сработает снова.")
        @Config.RangeDouble(min = 0.5, max = 120.0)
        public double steamCooldownSeconds = 4.0;

        @Config.Comment("«Пар»: общий урон ожога за всё время струи (полная сила плюс ослабление) без защиты, единиц здоровья (20 это всё здоровье игрока). Делится на удары каждые 5 тиков. Заметно больше, чем у «Жарки» (10): пар не поджигает, но бьёт сильнее. Обычная броня не спасает, урон режет только защита от жара.")
        @Config.RangeDouble(min = 0.0, max = 1000.0)
        public double steamDamage = 20.0;

        @Config.Comment("«Пар»: уровень опасности 1..5. Рейтинг защиты от жара «уровень × 100» гасит ожог целиком (по умолчанию 4: нужен рейтинг 400), меньший гасит часть.")
        @Config.RangeInt(min = 1, max = 5)
        public int steamLevel = 4;

        @Config.Comment("Скорость, с которой игрок бросает болт (клавиша B), и сколько живёт болт на земле после падения (секунд): за это время аномалия успевает его заметить.")
        @Config.RangeDouble(min = 0.5, max = 5.0)
        public double boltThrowSpeed = 1.6;

        @Config.Comment("Действует ли аномалия на игроков в творческом режиме (для проверок можно включить).")
        public boolean affectCreative = false;

        @Config.Comment("Подбрасывает ли трамплин выброшенные предметы.")
        public boolean affectItems = true;
    }

    public static class Stamina {

        @Config.Comment("Сколько выносливости тратит бег за секунду. При 12 с полного запаса (100) хватает примерно на 8 секунд. Больше число, быстрее устаёшь.")
        @Config.RangeDouble(min = 0.0, max = 200.0)
        public double drainPerSecond = 12.0;

        @Config.Comment("Сколько выносливости возвращается за секунду, когда игрок не бежит. Больше число, быстрее отдыхаешь.")
        @Config.RangeDouble(min = 0.0, max = 200.0)
        public double regenPerSecond = 10.0;

        @Config.Comment("Через сколько секунд после остановки начинается восстановление.")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double regenDelaySeconds = 1.2;

        @Config.Comment("Когда выносливость кончилась, бежать снова можно после восстановления до этой доли запаса (0.25 = четверть).")
        @Config.RangeDouble(min = 0.0, max = 1.0)
        public double recoverShare = 0.25;

        @Config.Comment("Сколько стоит прыжок во время бега (прыжок без бега стоит треть этого).")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double jumpCost = 4.0;
    }

    public static class Radiation {

        @Config.Comment("Во сколько раз сильнее или слабее урон от смертельной дозы (с 90%). 1.0 = как задумано, 0 = урона нет (смерть на 100% остаётся, если включена).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double damageScale = 1.0;

        @Config.Comment("Погибает ли игрок, когда доза дошла до предела (на экране 100%).")
        public boolean deathAtMaxDose = true;
    }

    public static class Toxic {

        @Config.Comment("Во сколько раз сильнее или слабее урон от отравления. 1.0 = как задумано, 0 = урона нет (смерть на 100% остаётся, если включена).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double damageScale = 1.0;

        @Config.Comment("Погибает ли игрок, когда доза отравления дошла до предела (на экране 100%).")
        public boolean deathAtMaxDose = true;
    }

    public static class Psi {

        @Config.Comment("Во сколько раз сильнее или слабее урон от пси-излучения. 1.0 = как задумано, 0 = урона нет (смерть на 100% остаётся, если включена).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double damageScale = 1.0;

        @Config.Comment("Погибает ли игрок, когда доза пси-излучения дошла до предела (на экране 100%).")
        public boolean deathAtMaxDose = true;
    }

    public static class Thermal {

        @Config.Comment("Во сколько раз сильнее или слабее урон от жара. 1.0 = как задумано, 0 = урона нет (смерть на 100% остаётся, если включена).")
        @Config.RangeDouble(min = 0.0, max = 10.0)
        public double damageScale = 1.0;

        @Config.Comment("Погибает ли игрок, когда доза перегрева дошла до предела (на экране 100%).")
        public boolean deathAtMaxDose = true;
    }

    public static class Emission {

        @Config.Comment("Самый короткий покой между выбросами, минут (длина каждого покоя случайная между этим числом и следующим). Автор: примерно три часа.")
        @Config.RangeDouble(min = 0.0, max = 100000.0)
        public double calmMinMinutes = 150.0;

        @Config.Comment("Самый длинный покой между выбросами, минут. Не меньше предыдущего числа.")
        @Config.RangeDouble(min = 0.0, max = 100000.0)
        public double calmMaxMinutes = 210.0;

        @Config.Comment("Предупреждение 1 («приближается выброс, найдите укрытие»): сколько секунд до предупреждения 2.")
        @Config.RangeDouble(min = 0.0, max = 36000.0)
        public double warning1Seconds = 180.0;

        @Config.Comment("Предупреждение 2 («выброс начинается, немедленно в укрытие»): сколько секунд до волны.")
        @Config.RangeDouble(min = 0.0, max = 36000.0)
        public double warning2Seconds = 60.0;

        @Config.Comment("Сколько секунд длится стадия 1 волны.")
        @Config.RangeDouble(min = 1.0, max = 36000.0)
        public double stage1Seconds = 45.0;

        @Config.Comment("Сколько секунд длится стадия 2 волны.")
        @Config.RangeDouble(min = 1.0, max = 36000.0)
        public double stage2Seconds = 45.0;

        @Config.Comment("Сколько секунд длится стадия 3 (смертельная) волны.")
        @Config.RangeDouble(min = 1.0, max = 36000.0)
        public double stage3Seconds = 60.0;

        @Config.Comment("Как часто бьёт удар по тем, кто на открытом месте, секунд (отсчёт от начала каждой стадии).")
        @Config.RangeDouble(min = 1.0, max = 3600.0)
        public double pulseSeconds = 15.0;

        @Config.Comment("Сила удара стадии 1 в процентах полного здоровья (как число на панели здоровья, 100 это всё здоровье).")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double stage1DamagePercent = 10.0;

        @Config.Comment("Сила удара стадии 2 в процентах полного здоровья.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double stage2DamagePercent = 25.0;

        @Config.Comment("Стадия 3: после первого удара у здорового игрока остаётся столько процентов здоровья (по просьбе автора 5-10), второй удар убивает.")
        @Config.RangeDouble(min = 0.0, max = 100.0)
        public double lethalLeavePercent = 7.5;

        @Config.Comment("Действует ли выброс на игроков в творческом режиме (наблюдателей не трогает никогда).")
        public boolean affectCreative = false;

        /** Числа в виде правил ядра. Бросает IllegalArgumentException, если они не сочетаются (например, максимум покоя меньше минимума). */
        public ru.despitechernobyl.core.emission.EmissionSettings toSettings() {
            return new ru.despitechernobyl.core.emission.EmissionSettings(calmMinMinutes * 60.0, calmMaxMinutes * 60.0, warning1Seconds, warning2Seconds,
                    new double[] {stage1Seconds, stage2Seconds, stage3Seconds}, pulseSeconds, stage1DamagePercent, stage2DamagePercent, lethalLeavePercent);
        }
    }

    public static class Death {

        @Config.Comment("Включено ли правило. false: при смерти остаётся всё (удобно для проверок и отладки). Правило игры keepInventory тоже сохраняет всё.")
        public boolean lossEnabled = true;

        @Config.Comment("true: потерянные предметы падают на землю там, где умер игрок (можно вернуться и забрать, или это добыча для других). false: пропадают бесследно.")
        public boolean dropLostItems = true;
    }
}
