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

    public static class Death {

        @Config.Comment("Включено ли правило. false: при смерти остаётся всё (удобно для проверок и отладки). Правило игры keepInventory тоже сохраняет всё.")
        public boolean lossEnabled = true;

        @Config.Comment("true: потерянные предметы падают на землю там, где умер игрок (можно вернуться и забрать, или это добыча для других). false: пропадают бесследно.")
        public boolean dropLostItems = true;
    }
}
