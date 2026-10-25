package ru.despitechernobyl.core.upgrade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.crafting.Ingredient;
import ru.despitechernobyl.core.radiation.HazardType;

/**
 * Правила улучшения брони: ступени (+1…+10) и модификации. Числа приходят из файла upgrades.json (читает слой Minecraft),
 * здесь только данные и проверки. Одно активное правило на игру: {@link #current()} (ставит {@link #install} при загрузке мода;
 * по умолчанию пусто: улучшений нет). Это правила (ядро): без Minecraft.
 */
public final class UpgradeRules {

    /** Модификация (специализированное улучшение): что даёт, пока установлена. */
    public static final class ModDef {
        private final String id;
        private final String itemId;
        private final String group;
        private final double bulletPoints;
        private final Map<HazardType, Double> protect;
        private final double weightPercent;
        private final double regenPerSecond;
        private final List<String> classes;

        public ModDef(String id, String itemId, String group, double bulletPoints, Map<HazardType, Double> protect,
                      double weightPercent, double regenPerSecond, List<String> classes) {
            if (id == null || id.isEmpty() || itemId == null || itemId.isEmpty()) {
                throw new IllegalArgumentException("bad mod: " + id);
            }
            this.id = id;
            this.itemId = itemId;
            this.group = group == null || group.isEmpty() ? id : group;
            this.bulletPoints = bulletPoints;
            EnumMap<HazardType, Double> copy = new EnumMap<>(HazardType.class);
            if (protect != null) {
                copy.putAll(protect);
            }
            this.protect = Collections.unmodifiableMap(copy);
            this.weightPercent = weightPercent;
            this.regenPerSecond = Math.max(0.0, regenPerSecond);
            this.classes = classes == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(classes));
        }

        public String getId() {
            return id;
        }

        /** Предмет-модификация, который тратится при установке. */
        public String getItemId() {
            return itemId;
        }

        /** Из одной группы на костюме можно поставить только одну модификацию (две пропитки сразу нельзя). */
        public String getGroup() {
            return group;
        }

        /** Прибавка к пулестойкости в процентных пунктах. */
        public double getBulletPoints() {
            return bulletPoints;
        }

        /** Прибавка к рейтингу защиты от опасности (0, если нет). */
        public double getProtect(HazardType type) {
            Double v = protect.get(type);
            return v == null ? 0.0 : v;
        }

        /** Изменение веса костюма в процентах (отрицательное облегчает). */
        public double getWeightPercent() {
            return weightPercent;
        }

        /** Сколько здоровья в секунду возвращает (0, если не лечит). */
        public double getRegenPerSecond() {
            return regenPerSecond;
        }

        /** Подходит ли классу костюма (пустой список: всем). */
        public boolean allowedFor(String armorClass) {
            return classes.isEmpty() || classes.contains(armorClass);
        }
    }

    /** Правила одного класса брони (лёгкий, средний, тяжёлый). */
    public static final class ClassDef {
        private final String name;
        private final String kitItem;
        private final int slots;
        private final List<Ingredient> materials;

        public ClassDef(String name, String kitItem, int slots, List<Ingredient> materials) {
            this.name = name;
            this.kitItem = kitItem;
            this.slots = Math.max(0, slots);
            this.materials = Collections.unmodifiableList(new ArrayList<>(materials));
        }

        public String getName() {
            return name;
        }

        /** Набор улучшения этого класса: тратится на каждую попытку. */
        public String getKitItem() {
            return kitItem;
        }

        /** Сколько модификаций помещается на костюм. */
        public int getSlots() {
            return slots;
        }

        /** Материалы одной ступени при множителе 1 (дальше множитель растёт со ступенью). */
        public List<Ingredient> getMaterials() {
            return materials;
        }
    }

    public static final UpgradeRules EMPTY = new UpgradeRules(0, new double[0], new double[0], new int[0], 6.0, 6.0,
            Collections.<ClassDef>emptyList(), Collections.<ModDef>emptyList());

    private static volatile UpgradeRules current = EMPTY;

    private final int maxGrade;
    private final double[] bulletBonus; // накопленная прибавка к пулестойкости на ступени N (индекс N-1)
    private final double[] failChance; // шанс срыва попытки улучшения ДО ступени N (0..1, индекс N-1)
    private final int[] materialMultiplier; // во сколько раз больше материалов для ступени N
    private final double gradeSeconds;
    private final double modSeconds;
    private final Map<String, ClassDef> classes = new LinkedHashMap<>();
    private final Map<String, ModDef> mods = new LinkedHashMap<>();
    private final Map<String, ModDef> modsByItem = new LinkedHashMap<>();

    public UpgradeRules(int maxGrade, double[] bulletBonus, double[] failChance, int[] materialMultiplier,
                        double gradeSeconds, double modSeconds, List<ClassDef> classList, List<ModDef> modList) {
        this.maxGrade = Math.max(0, maxGrade);
        this.bulletBonus = bulletBonus.clone();
        this.failChance = failChance.clone();
        this.materialMultiplier = materialMultiplier.clone();
        this.gradeSeconds = gradeSeconds;
        this.modSeconds = modSeconds;
        for (ClassDef c : classList) {
            classes.put(c.getName(), c);
        }
        for (ModDef m : modList) {
            mods.put(m.getId(), m);
            modsByItem.put(m.getItemId(), m);
        }
    }

    public static UpgradeRules current() {
        return current;
    }

    /** Ставит правила на всю игру (при загрузке мода или в тесте). */
    public static void install(UpgradeRules rules) {
        current = rules == null ? EMPTY : rules;
    }

    public int getMaxGrade() {
        return maxGrade;
    }

    /** Накопленная прибавка к пулестойкости (процентные пункты) на ступени {@code grade}: 0 на нулевой, растёт всё быстрее. */
    public double bulletBonus(int grade) {
        if (grade <= 0 || bulletBonus.length == 0) {
            return 0.0;
        }
        return bulletBonus[Math.min(grade, bulletBonus.length) - 1];
    }

    /** Шанс срыва попытки улучшить до ступени {@code targetGrade} (0..1). */
    public double failChance(int targetGrade) {
        if (targetGrade < 1 || failChance.length == 0) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, failChance[Math.min(targetGrade, failChance.length) - 1]));
    }

    /** Множитель количества материалов для ступени {@code targetGrade} (минимум 1). */
    public int materialMultiplier(int targetGrade) {
        if (targetGrade < 1 || materialMultiplier.length == 0) {
            return 1;
        }
        return Math.max(1, materialMultiplier[Math.min(targetGrade, materialMultiplier.length) - 1]);
    }

    public double getGradeSeconds() {
        return gradeSeconds;
    }

    public double getModSeconds() {
        return modSeconds;
    }

    public ClassDef classDef(String name) {
        return name == null ? null : classes.get(name);
    }

    public ModDef mod(String id) {
        return id == null ? null : mods.get(id);
    }

    /** Модификация по предмету-носителю (какой предмет в рюкзаке какую модификацию ставит) или null. */
    public ModDef modForItem(String itemId) {
        return itemId == null ? null : modsByItem.get(itemId);
    }

    public List<ModDef> allMods() {
        return Collections.unmodifiableList(new ArrayList<>(mods.values()));
    }

    /** Список предметов, нужных для одной попытки улучшить до ступени {@code targetGrade}: набор класса и материалы с множителем. */
    public List<Ingredient> gradeCost(String armorClass, int targetGrade) {
        List<Ingredient> result = new ArrayList<>();
        ClassDef def = classDef(armorClass);
        if (def == null) {
            return result;
        }
        result.add(new Ingredient(def.getKitItem(), 1));
        int k = materialMultiplier(targetGrade);
        for (Ingredient m : def.getMaterials()) {
            result.add(new Ingredient(m.getItemId(), m.getCount() * k));
        }
        return result;
    }
}
