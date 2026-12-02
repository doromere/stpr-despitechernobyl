package ru.despitechernobyl.core.npc;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Справочник профилей торговцев, загружаемый из {@code assets/despitechernobyl/traders.json}.
 */
public final class TraderCatalog {

    private static volatile TraderCatalog current = new TraderCatalog(Collections.<TraderProfile>emptyList());

    private final Map<String, TraderProfile> profiles = new LinkedHashMap<>();

    public TraderCatalog(Collection<TraderProfile> list) {
        if (list != null) {
            for (TraderProfile p : list) {
                if (p != null) {
                    profiles.put(p.getId(), p);
                }
            }
        }
    }

    public static TraderCatalog current() {
        return current;
    }

    public static void setCurrent(TraderCatalog catalog) {
        current = catalog != null ? catalog : new TraderCatalog(Collections.<TraderProfile>emptyList());
    }

    public TraderProfile get(String id) {
        return id == null ? null : profiles.get(id);
    }

    public Collection<TraderProfile> all() {
        return Collections.unmodifiableCollection(profiles.values());
    }

    public Collection<String> ids() {
        return Collections.unmodifiableSet(profiles.keySet());
    }
}
