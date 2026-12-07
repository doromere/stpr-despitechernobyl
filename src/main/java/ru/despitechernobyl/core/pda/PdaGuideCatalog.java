package ru.despitechernobyl.core.pda;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Каталог статей справочника ПДА с фильтрацией по категории и поиском.
 * Это правила (ядро): без Minecraft и OpenGL.
 */
public final class PdaGuideCatalog {

    private final List<PdaGuideEntry> entries;

    public PdaGuideCatalog(List<PdaGuideEntry> entries) {
        this.entries = entries == null
                ? Collections.<PdaGuideEntry>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public List<PdaGuideEntry> all() {
        return entries;
    }

    public int size() {
        return entries.size();
    }

    public List<PdaGuideEntry> filter(PdaGuideEntry.Category category, String query) {
        List<PdaGuideEntry> out = new ArrayList<>();
        for (PdaGuideEntry e : entries) {
            if (category != null && category != PdaGuideEntry.Category.ALL && e.category != category) {
                continue;
            }
            if (e.matchesQuery(query)) {
                out.add(e);
            }
        }
        return out;
    }

    public PdaGuideEntry byId(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (PdaGuideEntry e : entries) {
            if (id.equals(e.id)) {
                return e;
            }
        }
        return null;
    }
}
