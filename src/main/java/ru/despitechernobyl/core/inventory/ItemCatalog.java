package ru.despitechernobyl.core.inventory;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Справочник предметов: id -> свойства (размер, вес, слот). Предмета нет в справочнике: берётся значение по умолчанию (1×1, стопка 1, без веса),
 * поэтому предмет из другого мода или удалённый из справочника не пропадает из сохранения.
 */
public final class ItemCatalog {

    private final Map<String, ItemSpec> specs = new HashMap<>();

    public ItemCatalog(Collection<ItemSpec> items) {
        for (ItemSpec spec : items) {
            if (specs.put(spec.getId(), spec) != null) {
                throw new IllegalArgumentException("duplicate item id: " + spec.getId());
            }
        }
    }

    public static ItemCatalog empty() {
        return new ItemCatalog(java.util.Collections.<ItemSpec>emptyList());
    }

    /** Свойства предмета или значение по умолчанию. */
    public ItemSpec get(String id) {
        ItemSpec spec = specs.get(id);
        return spec != null ? spec : ItemSpec.simple(id);
    }

    /** Все предметы справочника. */
    public Collection<ItemSpec> all() {
        return java.util.Collections.unmodifiableCollection(specs.values());
    }

    public boolean contains(String id) {
        return specs.containsKey(id);
    }

    public int size() {
        return specs.size();
    }
}
