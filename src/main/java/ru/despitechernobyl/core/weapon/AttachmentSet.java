package ru.despitechernobyl.core.weapon;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Какие обвесы сейчас стоят на оружии и какие из них включены (например, лазер).
 * Новый обвес в занятое место вытесняет прежний. Это правила (ядро): без Minecraft.
 */
public final class AttachmentSet {

    private final WeaponLayout layout;
    private final Set<String> installed = new LinkedHashSet<>();
    private final Set<String> switchedOff = new LinkedHashSet<>();

    public AttachmentSet(WeaponLayout layout) {
        this.layout = layout;
        for (Attachment a : layout.attachments()) {
            if (a.installedByDefault) {
                install(a.id);
            }
        }
    }

    /** Ставит обвес; обвес из того же места снимается. Возвращает false, если такого обвеса нет. */
    public boolean install(String id) {
        Attachment a = layout.attachment(id);
        if (a == null) {
            return false;
        }
        for (Attachment other : layout.attachments()) {
            if (other.slot.equals(a.slot) && !other.id.equals(id)) {
                installed.remove(other.id);
                switchedOff.remove(other.id);
            }
        }
        installed.add(id);
        return true;
    }

    public boolean remove(String id) {
        switchedOff.remove(id);
        return installed.remove(id);
    }

    public void clear() {
        installed.clear();
        switchedOff.clear();
    }

    public boolean has(String id) {
        return installed.contains(id);
    }

    public List<String> installedIds() {
        return Collections.unmodifiableList(new ArrayList<>(installed));
    }

    /** Включает или выключает обвес (лазер); у не поставленного обвеса ничего не меняет. */
    public boolean setEnabled(String id, boolean enabled) {
        if (!installed.contains(id)) {
            return false;
        }
        if (enabled) {
            switchedOff.remove(id);
        } else {
            switchedOff.add(id);
        }
        return true;
    }

    public boolean isEnabled(String id) {
        return installed.contains(id) && !switchedOff.contains(id);
    }

    /** Видна ли группа частей модели: основа всегда, остальное по обвесам. */
    public boolean isGroupVisible(String group) {
        if (layout.alwaysGroups().contains(group)) {
            return true;
        }
        for (String id : installed) {
            Attachment a = layout.attachment(id);
            if (a.groups.contains(group)) {
                return true;
            }
            if (a.toggleGroups.contains(group) && !switchedOff.contains(id)) {
                return true;
            }
        }
        for (String slot : layout.slotsWithDefaults()) {
            if (group.equals(layout.fallbackGroup(slot)) && !slotOccupied(slot)) {
                return true;
            }
        }
        return false;
    }

    private boolean slotOccupied(String slot) {
        for (String id : installed) {
            if (layout.attachment(id).slot.equals(slot)) {
                return true;
            }
        }
        return false;
    }

    /** Ёмкость магазина: у поставленного магазина его, иначе штатная (0, если для места не задана). */
    public int magazineCapacity(String slot) {
        for (String id : installed) {
            Attachment a = layout.attachment(id);
            if (a.slot.equals(slot) && a.capacity > 0) {
                return a.capacity;
            }
        }
        return layout.fallbackCapacity(slot);
    }
}
