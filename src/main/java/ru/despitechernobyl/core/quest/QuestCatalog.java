package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ru.despitechernobyl.core.scene.SceneDefinition;

/**
 * Реестр всех загруженных квестов, деревьев диалогов и скриптовых сцен (из assets/despitechernobyl/quests.json).
 */
public final class QuestCatalog {

    public static final QuestCatalog EMPTY = new QuestCatalog(
            Collections.<QuestDefinition>emptyList(),
            Collections.<DialogTree>emptyList(),
            Collections.<SceneDefinition>emptyList()
    );

    private static volatile QuestCatalog current = EMPTY;

    private final Map<String, QuestDefinition> quests;
    private final Map<String, DialogTree> dialogs;
    private final Map<String, SceneDefinition> scenes;

    public QuestCatalog(Collection<QuestDefinition> quests, Collection<DialogTree> dialogs) {
        this(quests, dialogs, Collections.<SceneDefinition>emptyList());
    }

    public QuestCatalog(Collection<QuestDefinition> quests, Collection<DialogTree> dialogs,
                        Collection<SceneDefinition> scenes) {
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
        Map<String, SceneDefinition> sm = new LinkedHashMap<>();
        if (scenes != null) {
            for (SceneDefinition s : scenes) {
                if (s != null && !s.getId().isEmpty()) {
                    sm.put(s.getId(), s);
                }
            }
        }
        this.quests = Collections.unmodifiableMap(qm);
        this.dialogs = Collections.unmodifiableMap(dm);
        this.scenes = Collections.unmodifiableMap(sm);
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

    public SceneDefinition scene(String id) {
        return id == null ? null : scenes.get(id);
    }

    public Collection<SceneDefinition> allScenes() {
        return scenes.values();
    }

    public List<String> sceneIds() {
        return new ArrayList<>(scenes.keySet());
    }
}
