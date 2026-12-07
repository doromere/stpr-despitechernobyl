package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Стадия квеста: заголовок, пояснение для журнала, список целей и ограничения.
 */
public final class QuestStage {

    private final int index;
    private final String title;
    private final String description;
    private final List<QuestObjective> objectives;
    private final QuestConstraints constraints;
    private final String onStartSceneId;
    private final int uiX;
    private final int uiY;

    public QuestStage(int index, String title, String description,
                      List<QuestObjective> objectives, QuestConstraints constraints) {
        this(index, title, description, objectives, constraints, "", 0, 0);
    }

    public QuestStage(int index, String title, String description,
                      List<QuestObjective> objectives, QuestConstraints constraints, int uiX, int uiY) {
        this(index, title, description, objectives, constraints, "", uiX, uiY);
    }

    public QuestStage(int index, String title, String description,
                      List<QuestObjective> objectives, QuestConstraints constraints,
                      String onStartSceneId, int uiX, int uiY) {
        this.index = Math.max(0, index);
        this.title = title == null ? "" : title;
        this.description = description == null ? "" : description;
        this.objectives = objectives == null
                ? Collections.<QuestObjective>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(objectives));
        this.constraints = constraints == null ? QuestConstraints.NONE : constraints;
        this.onStartSceneId = onStartSceneId == null ? "" : onStartSceneId.trim();
        this.uiX = uiX;
        this.uiY = uiY;
    }

    public String getOnStartSceneId() {
        return onStartSceneId;
    }

    public int getUiX() {
        return uiX;
    }

    public int getUiY() {
        return uiY;
    }

    public boolean hasExplicitUiPos() {
        return uiX != 0 || uiY != 0;
    }

    public int getIndex() {
        return index;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public List<QuestObjective> getObjectives() {
        return objectives;
    }

    public QuestConstraints getConstraints() {
        return constraints;
    }
}
