package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Реестр всех загруженных квестов и деревьев диалогов (из assets/despitechernobyl/quests.json).
 */
public final class QuestCatalog {

    public static final QuestCatalog EMPTY = new QuestCatalog(
            Collections.<QuestDefinition>emptyList(),
            Collections.<DialogTree>emptyList()
    );

    private static volatile QuestCatalog current = EMPTY;

    private final Map<String, QuestDefinition> quests;
    private final Map<String, DialogTree> dialogs;

    public QuestCatalog(Collection<QuestDefinition> quests, Collection<DialogTree> dialogs) {
        Map<String, QuestDefinition> qm = new LinkedHashMap<>();
        if (quests != null) {
            for (QuestDefinition q : quests) {
                if (q != null && !q.getId().isEmpty()) {
                    qm.put(q.getId(), q);
                }
            }
        }
        Map<String, DialogTree> dm = new LinkedHashMap<>();
        if (dialogs != null) {
            for (DialogTree d : dialogs) {
                if (d != null && !d.getId().isEmpty()) {
                    dm.put(d.getId(), d);
                }
            }
        }
        this.quests = Collections.unmodifiableMap(qm);
        this.dialogs = Collections.unmodifiableMap(dm);
    }

    public static QuestCatalog current() {
        return current;
    }

    public static void install(QuestCatalog catalog) {
        current = catalog == null ? EMPTY : catalog;
    }

    public QuestDefinition quest(String id) {
        return id == null ? null : quests.get(id);
    }

    public DialogTree dialog(String id) {
        return id == null ? null : dialogs.get(id);
    }

    public Collection<QuestDefinition> allQuests() {
        return quests.values();
    }

    public Collection<DialogTree> allDialogs() {
        return dialogs.values();
    }

    public List<String> questIds() {
        return new ArrayList<>(quests.keySet());
    }

    public List<String> dialogIds() {
        return new ArrayList<>(dialogs.keySet());
    }
}
