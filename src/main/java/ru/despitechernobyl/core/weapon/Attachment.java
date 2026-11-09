package ru.despitechernobyl.core.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Обвес оружия: что показывать на модели, в какое место он ставится и что даёт.
 * Обвесы одного места ({@link #slot}) друг друга исключают: например, подствольный гранатомёт и передняя рукоять
 * стоят под цевьём в одном месте, а магазины идут по одному из трёх.
 * Это правила (ядро): без Minecraft.
 */
public final class Attachment {

    public final String id;
    /** Место: обвесы с одним местом нельзя поставить вместе. */
    public final String slot;
    /** Группы частей модели, которые видны, пока обвес стоит. */
    public final List<String> groups;
    /** Группы, которые видны, только пока обвес стоит и включён (например, луч лазера). */
    public final List<String> toggleGroups;
    /** Для магазинов: сколько патронов; 0, если обвес не меняет ёмкость. */
    public final int capacity;
    /** Стоит ли обвес на новом оружии. */
    public final boolean installedByDefault;

    public Attachment(String id, String slot, List<String> groups, List<String> toggleGroups, int capacity,
                      boolean installedByDefault) {
        if (id == null || id.isEmpty() || slot == null || slot.isEmpty()) {
            throw new IllegalArgumentException("attachment needs id and slot");
        }
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity must not be negative");
        }
        this.id = id;
        this.slot = slot;
        this.groups = Collections.unmodifiableList(new ArrayList<>(groups));
        this.toggleGroups = Collections.unmodifiableList(new ArrayList<>(toggleGroups));
        this.capacity = capacity;
        this.installedByDefault = installedByDefault;
    }
}
