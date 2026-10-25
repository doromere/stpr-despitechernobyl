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

    /** Новый предмет: 100%, без улучшений. */
    public static final ItemState NEW = new ItemState(Condition.MAX, 0, Collections.<String>emptyList());

    public static final int MAX_MODS = 8;

    private final float condition;
    private final int grade;
    private final List<String> mods; // отсортирован, без повторов

    public ItemState(float condition, int grade, Collection<String> mods) {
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
    }

    /** Состояние только с износом (без улучшений). */
    public static ItemState of(float condition) {
        return new ItemState(condition, 0, Collections.<String>emptyList());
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

    public ItemState withCondition(float newCondition) {
        return new ItemState(newCondition, grade, mods);
    }

    public ItemState withGrade(int newGrade) {
        return new ItemState(condition, newGrade, mods);
    }

    public ItemState withMod(String id) {
        List<String> next = new ArrayList<>(mods);
        next.add(id);
        return new ItemState(condition, grade, next);
    }

    /** Состояние в том виде, в каком его может иметь предмет: без износа 100%, без улучшений ни ступени, ни модификаций. */
    public ItemState normalizedFor(ItemSpec spec) {
        float c = spec.isDurable() ? condition : Condition.MAX;
        int g = spec.isUpgradable() ? grade : 0;
        List<String> m = spec.isUpgradable() ? mods : Collections.<String>emptyList();
        if (c == condition && g == grade && m == mods) {
            return this;
        }
        return new ItemState(c, g, m);
    }

    public boolean isNew() {
        return condition >= Condition.MAX && grade == 0 && mods.isEmpty();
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
        return Float.compare(condition, other.condition) == 0 && grade == other.grade && mods.equals(other.mods);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * Float.floatToIntBits(condition) + grade) + mods.hashCode();
    }

    @Override
    public String toString() {
        return condition + "/+" + grade + mods;
    }
}
