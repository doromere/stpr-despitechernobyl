package ru.despitechernobyl.core.quest;

/**
 * Условное правило выбора стартового узла диалога.
 * Правила в {@link DialogTree#getEntryRules()} проверяются сверху вниз:
 * первое правило, чьё условие выполняется (и целевой узел существует), становится точкой входа в разговор.
 */
public final class DialogEntryRule {

    private final String targetNodeId;
    private final DialogCondition condition;
    private final String label;

    public DialogEntryRule(String targetNodeId, DialogCondition condition, String label) {
        this.targetNodeId = targetNodeId == null ? "" : targetNodeId.trim();
        this.condition = condition == null ? DialogCondition.ALWAYS : condition;
        this.label = label == null ? "" : label.trim();
    }

    public String getTargetNodeId() {
        return targetNodeId;
    }

    public DialogCondition getCondition() {
        return condition;
    }

    public String getLabel() {
        return label;
    }
}
