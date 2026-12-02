package ru.despitechernobyl.core.inventory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * Состояние конкретного экземпляра предмета: износ в процентах, ступень улучшения («+3») и установленные модификации.
 * Неизменяемое. Предметы с разным состоянием не сливаются в стопку. Предмет без износа или без улучшений всегда хранит значения
 * по умолчанию (см. {@link #normalizedFor}). Это правила (ядро): без Minecraft.
 */
public final class ItemState {

    /** Новый предмет: 100%, без улучшений и изучения. */
    public static final ItemState NEW = new ItemState(Condition.MAX, 0, Collections.<String>emptyList(), false, Condition.MAX);

    public static final int MAX_MODS = 8;

    private final float condition;
    private final int grade;
    private final List<String> mods; // отсортирован, без повторов
    private final boolean studied;
    private final float efficiency; // 0..100 у изученного артефакта; у неизученного не используется (100)

    public ItemState(float condition, int grade, Collection<String> mods) {
        this(condition, grade, mods, false, Condition.MAX);
    }

    public ItemState(float condition, int grade, Collection<String> mods, boolean studied, float efficiency) {
        this.condition = Condition.clamp(condition);
        this.grade = Math.max(0, Math.min(99, grade));
        TreeSet<String> sorted = new TreeSet<>();
        if (mods != null) {
            for (String mod : mods) {
                if (mod != null && !mod.isEmpty() && sorted.size() < MAX_MODS) {
                    sorted.add(mod);
                }
            }
        }
        this.mods = Collections.unmodifiableList(new ArrayList<>(sorted));
        this.studied = studied;
        this.efficiency = studied ? Condition.clamp(efficiency) : Condition.MAX;
    }

    /** Состояние только с износом (без улучшений). */
    public static ItemState of(float condition) {
        return new ItemState(condition, 0, Collections.<String>emptyList(), false, Condition.MAX);
    }

    public float getCondition() {
        return condition;
    }

    /** Ступень улучшения: 0 это без улучшений, 10 максимум. */
    public int getGrade() {
        return grade;
    }

    /** Идентификаторы установленных модификаций (по алфавиту). */
    public List<String> getMods() {
        return mods;
    }

    public boolean hasMod(String id) {
        return mods.contains(id);
    }

    /** Изучен ли артефакт у учёного (изученный становится личным и изнашивается на поясе). */
    public boolean isStudied() {
        return studied;
    }

    /** Эффективность изученного артефакта (0..100%). Влияет на характеристики и цену продажи скупщику. */
    public float getEfficiency() {
        return efficiency;
    }

    public ItemState withCondition(float newCondition) {
        return new ItemState(newCondition, grade, mods, studied, efficiency);
    }

    public ItemState withGrade(int newGrade) {
        return new ItemState(condition, newGrade, mods, studied, efficiency);
    }

    public ItemState withMod(String id) {
        List<String> next = new ArrayList<>(mods);
        next.add(id);
        return new ItemState(condition, grade, next, studied, efficiency);
    }

    /** Копия в изученном виде с заданным параметром эффективности (0..100%). */
    public ItemState withStudied(float newEfficiency) {
        return new ItemState(condition, grade, mods, true, newEfficiency);
    }

    /** Коэффициент характеристик артефакта: 0 при поломке (0%), efficiency/100 у изученного, 1.0 у неизученного. */
    public double artifactScale() {
        if (Condition.isBroken(condition)) {
            return 0.0;
        }
        return studied ? Condition.clamp(efficiency) / Condition.MAX : 1.0;
    }

    /** Состояние в том виде, в каком его может иметь предмет: без износа 100%, без улучшений и без изучения для не-артефактов. */
    public ItemState normalizedFor(ItemSpec spec) {
        float c = spec.hasCondition() ? condition : Condition.MAX;
        int g = spec.isUpgradable() ? grade : 0;
        List<String> m = spec.isUpgradable() ? mods : Collections.<String>emptyList();
        boolean s = spec.isArtifact() && studied;
        float e = s ? efficiency : Condition.MAX;
        if (c == condition && g == grade && m == mods && s == studied && e == efficiency) {
            return this;
        }
        return new ItemState(c, g, m, s, e);
    }

    public boolean isNew() {
        return condition >= Condition.MAX && grade == 0 && mods.isEmpty() && !studied;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ItemState)) {
            return false;
        }
        ItemState other = (ItemState) o;
        return Float.compare(condition, other.condition) == 0
                && grade == other.grade
                && studied == other.studied
                && Float.compare(efficiency, other.efficiency) == 0
                && mods.equals(other.mods);
    }

    @Override
    public int hashCode() {
        int h = Float.floatToIntBits(condition);
        h = 31 * h + grade;
        h = 31 * h + mods.hashCode();
        h = 31 * h + (studied ? 1 : 0);
        h = 31 * h + Float.floatToIntBits(efficiency);
        return h;
    }

    @Override
    public String toString() {
        return condition + "/+" + grade + mods + (studied ? "/studied:" + efficiency : "");
    }
}
