package ru.despitechernobyl.core.quest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Дерево ветвящихся диалогов NPC (истории, лор, выдача и сдача квестов, моральные развилки).
 */
public final class DialogTree {

    private final String id;
    private final String rootNodeId;
    private final Map<String, DialogNode> nodes;

    public DialogTree(String id, String rootNodeId, Map<String, DialogNode> nodes) {
        this.id = id == null ? "" : id.trim();
        this.rootNodeId = rootNodeId == null || rootNodeId.trim().isEmpty() ? "root" : rootNodeId.trim();
        this.nodes = nodes == null
                ? Collections.<String, DialogNode>emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(nodes));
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

    public DialogNode getNode(String nodeId) {
        String key = nodeId == null || nodeId.trim().isEmpty() ? rootNodeId : nodeId.trim();
        DialogNode n = nodes.get(key);
        if (n != null) {
            return n;
        }
        return nodes.get(rootNodeId);
    }
}
