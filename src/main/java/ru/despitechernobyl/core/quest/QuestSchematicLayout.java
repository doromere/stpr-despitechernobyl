package ru.despitechernobyl.core.quest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

/**
 * Расчёт координат узлов на визуальной схеме диалога и квеста (чистое ядро, без MC/GL).
 */
public final class QuestSchematicLayout {

    public static final int NODE_COL_GAP = 320;
    public static final int NODE_ROW_GAP = 220;

    private QuestSchematicLayout() {
    }

    /**
     * Считает упорядоченные (x, y) для всех узлов {@link DialogTree} по глубине от rootNodeId (BFS).
     */
    public static Map<String, int[]> autoLayoutDialog(DialogTree tree) {
        Map<String, int[]> positions = new LinkedHashMap<>();
        if (tree == null || tree.getNodes().isEmpty()) {
            return positions;
        }
        Map<String, Integer> depths = new LinkedHashMap<>();
        Queue<String> queue = new ArrayDeque<>();
        String root = tree.getRootNodeId();
        if (tree.getNodes().containsKey(root)) {
            depths.put(root, 0);
            queue.add(root);
        }
        for (DialogEntryRule rule : tree.getEntryRules()) {
            if (rule != null && tree.getNodes().containsKey(rule.getTargetNodeId())
                    && !depths.containsKey(rule.getTargetNodeId())) {
                depths.put(rule.getTargetNodeId(), 0);
                queue.add(rule.getTargetNodeId());
            }
        }
        while (!queue.isEmpty()) {
            String curId = queue.poll();
            int depth = depths.get(curId);
            DialogNode node = tree.getNodes().get(curId);
            if (node == null) {
                continue;
            }
            for (DialogChoice ch : node.getChoices()) {
                String next = ch.getEffect().getNextNodeId();
                if (next.isEmpty() || "close".equals(next) || !tree.getNodes().containsKey(next)) {
                    continue;
                }
                if (!depths.containsKey(next)) {
                    depths.put(next, depth + 1);
                    queue.add(next);
                }
            }
        }
        int maxDepth = 0;
        for (int d : depths.values()) {
            maxDepth = Math.max(maxDepth, d);
        }
        // Недостижимые узлы раскладываем в отдельной колонке справа
        int orphanCol = depths.isEmpty() ? 0 : maxDepth + 1;
        for (String id : tree.getNodes().keySet()) {
            if (!depths.containsKey(id)) {
                depths.put(id, orphanCol);
            }
        }
        Map<Integer, List<String>> cols = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : depths.entrySet()) {
            cols.computeIfAbsent(e.getValue(), k -> new ArrayList<String>()).add(e.getKey());
        }
        for (Map.Entry<Integer, List<String>> e : cols.entrySet()) {
            int col = e.getKey();
            List<String> ids = e.getValue();
            int totalH = (ids.size() - 1) * NODE_ROW_GAP;
            int startY = 80 + Math.max(0, (360 - totalH) / 2);
            for (int row = 0; row < ids.size(); row++) {
                positions.put(ids.get(row), new int[] { 60 + col * NODE_COL_GAP, startY + row * NODE_ROW_GAP });
            }
        }
        return positions;
    }

    /** Собирает уникальные имена всех флагов, встречающихся в диалогах и квестах каталога. */
    public static List<String> collectAllKnownFlags(QuestCatalog catalog) {
        Set<String> flags = new LinkedHashSet<>();
        if (catalog == null) {
            return new ArrayList<>(flags);
        }
        for (QuestDefinition q : catalog.allQuests()) {
            flags.addAll(q.getRequiredFlags());
            flags.addAll(q.getForbiddenFlags());
            flags.addAll(q.getRewards().getSetFlags());
            flags.addAll(q.getRewards().getClearFlags());
        }
        for (DialogTree d : catalog.allDialogs()) {
            for (DialogEntryRule rule : d.getEntryRules()) {
                flags.addAll(rule.getCondition().getRequiredFlags());
                flags.addAll(rule.getCondition().getForbiddenFlags());
            }
            for (DialogNode n : d.getNodes().values()) {
                for (DialogChoice c : n.getChoices()) {
                    flags.addAll(c.getCondition().getRequiredFlags());
                    flags.addAll(c.getCondition().getForbiddenFlags());
                    flags.addAll(c.getEffect().getSetFlags());
                    flags.addAll(c.getEffect().getClearFlags());
                }
            }
        }
        return new ArrayList<>(flags);
    }
}
