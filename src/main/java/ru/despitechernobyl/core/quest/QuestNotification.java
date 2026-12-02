package ru.despitechernobyl.core.quest;

/**
 * Событие изменения квеста, которое игровой слой превращает в уведомление на HUD и звук.
 */
public final class QuestNotification {

    public enum Kind {
        STARTED,
        STAGE_ADVANCED,
        READY_TO_TURN_IN,
        COMPLETED,
        FAILED,
        OBJECTIVE_UPDATED
    }

    private final Kind kind;
    private final String questId;
    private final String questTitle;
    private final QuestCategory category;
    private final String detail;
    private final boolean stashOverflow;

    public QuestNotification(Kind kind, String questId, String questTitle,
                             QuestCategory category, String detail, boolean stashOverflow) {
        this.kind = kind;
        this.questId = questId == null ? "" : questId;
        this.questTitle = questTitle == null ? "" : questTitle;
        this.category = category == null ? QuestCategory.SIDE : category;
        this.detail = detail == null ? "" : detail;
        this.stashOverflow = stashOverflow;
    }

    public Kind getKind() {
        return kind;
    }

    public String getQuestId() {
        return questId;
    }

    public String getQuestTitle() {
        return questTitle;
    }

    public QuestCategory getCategory() {
        return category;
    }

    public String getDetail() {
        return detail;
    }

    public boolean isStashOverflow() {
        return stashOverflow;
    }
}
