package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Дерево ветвящихся диалогов NPC (истории, лор, выдача и сдача квестов, моральные развилки,
 * условные точки входа {@link DialogEntryRule}).
 */
public final class DialogTree {

    private final String id;
    private final String rootNodeId;
    private final Map<String, DialogNode> nodes;
    private final List<DialogEntryRule> entryRules;

    public DialogTree(String id, String rootNodeId, Map<String, DialogNode> nodes) {
        this(id, rootNodeId, nodes, Collections.<DialogEntryRule>emptyList());
    }

    public DialogTree(String id, String rootNodeId, Map<String, DialogNode> nodes, List<DialogEntryRule> entryRules) {
        this.id = id == null ? "" : id.trim();
        this.rootNodeId = rootNodeId == null || rootNodeId.trim().isEmpty() ? "root" : rootNodeId.trim();
        this.nodes = nodes == null
                ? Collections.<String, DialogNode>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
        this.entryRules = entryRules == null
                ? Collections.<DialogEntryRule>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(entryRules));
    }

    public String getId() {
        return id;
    }

    public String getRootNodeId() {
        return rootNodeId;
    }

    public Map<String, DialogNode> getNodes() {
        return nodes;
    }

    /** Упорядоченный список правил выбора стартового узла (проверяются сверху вниз; запасной — {@link #getRootNodeId()}). */
    public List<DialogEntryRule> getEntryRules() {
        return entryRules;
    }

    public DialogNode getNode(String nodeId) {
        String key = nodeId == null || nodeId.trim().isEmpty() ? rootNodeId : nodeId.trim();
        DialogNode n = nodes.get(key);
        if (n != null) {
            return n;
        }
        return nodes.get(rootNodeId);
    }
}
