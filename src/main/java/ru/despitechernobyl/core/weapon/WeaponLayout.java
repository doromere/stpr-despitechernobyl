package ru.despitechernobyl.core.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Какие обвесы есть у оружия и какие части модели видны всегда.
 * Для места без обвеса можно задать «штатную» группу и ёмкость (магазин на 30 патронов, пока не поставлен другой).
 * Это правила (ядро): без Minecraft.
 */
public final class WeaponLayout {

    private final List<String> alwaysGroups;
    private final Map<String, Attachment> attachments = new LinkedHashMap<>();
    private final Map<String, String> fallbackGroup = new LinkedHashMap<>();
    private final Map<String, Integer> fallbackCapacity = new LinkedHashMap<>();

    public WeaponLayout(List<String> alwaysGroups, List<Attachment> list) {
        this.alwaysGroups = Collections.unmodifiableList(new ArrayList<>(alwaysGroups));
        for (Attachment a : list) {
            if (attachments.put(a.id, a) != null) {
                throw new IllegalArgumentException("duplicate attachment " + a.id);
            }
        }
    }

    /** Штатная группа и ёмкость для места, пока в нём нет обвеса. */
    public WeaponLayout withSlotDefault(String slot, String group, int capacity) {
        fallbackGroup.put(slot, group);
        fallbackCapacity.put(slot, capacity);
        return this;
    }

    public List<String> alwaysGroups() {
        return alwaysGroups;
    }

    public Attachment attachment(String id) {
        return attachments.get(id);
    }

    public List<Attachment> attachments() {
        return Collections.unmodifiableList(new ArrayList<>(attachments.values()));
    }

    public String fallbackGroup(String slot) {
        return fallbackGroup.get(slot);
    }

    public int fallbackCapacity(String slot) {
        Integer c = fallbackCapacity.get(slot);
        return c == null ? 0 : c;
    }

    public Iterable<String> slotsWithDefaults() {
        return Collections.unmodifiableSet(fallbackGroup.keySet());
    }
}
