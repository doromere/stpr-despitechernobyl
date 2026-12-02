package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Описание квеста: категория, условия выдачи, ограничения, стадии и награды.
 */
public final class QuestDefinition {

    private final String id;
    private final String title;
    private final String description;
    private final QuestCategory category;
    private final boolean repeatable;
    private final int cooldownSeconds;
    private final String giverName;
    private final boolean autoComplete;
    private final List<String> requiredCompletedQuests;
    private final List<String> requiredFlags;
    private final List<String> forbiddenFlags;
    private final QuestConstraints constraints;
    private final List<QuestStage> stages;
    private final QuestRewards rewards;

    private QuestDefinition(Builder b) {
        this.id = b.id;
        this.title = b.title;
        this.description = b.description;
        this.category = b.category != null ? b.category : QuestCategory.SIDE;
        this.repeatable = b.repeatable;
        this.cooldownSeconds = Math.max(0, b.cooldownSeconds);
        this.giverName = b.giverName == null ? "" : b.giverName;
        this.autoComplete = b.autoComplete;
        this.requiredCompletedQuests = Collections.unmodifiableList(new ArrayList<>(b.requiredCompletedQuests));
        this.requiredFlags = Collections.unmodifiableList(new ArrayList<>(b.requiredFlags));
        this.forbiddenFlags = Collections.unmodifiableList(new ArrayList<>(b.forbiddenFlags));
        this.constraints = b.constraints == null ? QuestConstraints.NONE : b.constraints;
        this.stages = Collections.unmodifiableList(new ArrayList<>(b.stages));
        this.rewards = b.rewards == null ? QuestRewards.EMPTY : b.rewards;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public QuestCategory getCategory() {
        return category;
    }

    public boolean isRepeatable() {
        return repeatable;
    }

    public int getCooldownSeconds() {
        return cooldownSeconds;
    }

    public String getGiverName() {
        return giverName;
    }

    public boolean isAutoComplete() {
        return autoComplete;
    }

    public List<String> getRequiredCompletedQuests() {
        return requiredCompletedQuests;
    }

    public List<String> getRequiredFlags() {
        return requiredFlags;
    }

    public List<String> getForbiddenFlags() {
        return forbiddenFlags;
    }

    public QuestConstraints getConstraints() {
        return constraints;
    }

    public List<QuestStage> getStages() {
        return stages;
    }

    public QuestRewards getRewards() {
        return rewards;
    }

    public QuestStage getStage(int index) {
        if (index < 0 || index >= stages.size()) {
            return null;
        }
        return stages.get(index);
    }

    public QuestConstraints effectiveConstraints(int stageIndex) {
        QuestStage stage = getStage(stageIndex);
        return QuestConstraints.combine(constraints, stage == null ? QuestConstraints.NONE : stage.getConstraints());
    }

    public static final class Builder {
        private final String id;
        private String title = "";
        private String description = "";
        private QuestCategory category = QuestCategory.SIDE;
        private boolean repeatable = false;
        private int cooldownSeconds = 0;
        private String giverName = "";
        private boolean autoComplete = false;
        private final List<String> requiredCompletedQuests = new ArrayList<>();
        private final List<String> requiredFlags = new ArrayList<>();
        private final List<String> forbiddenFlags = new ArrayList<>();
        private QuestConstraints constraints = QuestConstraints.NONE;
        private final List<QuestStage> stages = new ArrayList<>();
        private QuestRewards rewards = QuestRewards.EMPTY;

        public Builder(String id) {
            this.id = id == null ? "" : id.trim();
        }

        public Builder title(String title) {
            this.title = title == null ? "" : title;
            return this;
        }

        public Builder description(String description) {
            this.description = description == null ? "" : description;
            return this;
        }

        public Builder category(QuestCategory category) {
            if (category != null) {
                this.category = category;
            }
            return this;
        }

        public Builder repeatable(boolean repeatable) {
            this.repeatable = repeatable;
            return this;
        }

        public Builder cooldownSeconds(int cooldownSeconds) {
            this.cooldownSeconds = cooldownSeconds;
            return this;
        }

        public Builder giverName(String giverName) {
            this.giverName = giverName;
            return this;
        }

        public Builder autoComplete(boolean autoComplete) {
            this.autoComplete = autoComplete;
            return this;
        }

        public Builder requiredCompletedQuests(List<String> ids) {
            this.requiredCompletedQuests.clear();
            if (ids != null) {
                this.requiredCompletedQuests.addAll(ids);
            }
            return this;
        }

        public Builder requiredFlags(List<String> flags) {
            this.requiredFlags.clear();
            if (flags != null) {
                this.requiredFlags.addAll(flags);
            }
            return this;
        }

        public Builder forbiddenFlags(List<String> flags) {
            this.forbiddenFlags.clear();
            if (flags != null) {
                this.forbiddenFlags.addAll(flags);
            }
            return this;
        }

        public Builder constraints(QuestConstraints constraints) {
            this.constraints = constraints;
            return this;
        }

        public Builder stages(List<QuestStage> stages) {
            this.stages.clear();
            if (stages != null) {
                this.stages.addAll(stages);
            }
            return this;
        }

        public Builder addStage(QuestStage stage) {
            if (stage != null) {
                this.stages.add(stage);
            }
            return this;
        }

        public Builder rewards(QuestRewards rewards) {
            this.rewards = rewards;
            return this;
        }

        public QuestDefinition build() {
            return new QuestDefinition(this);
        }
    }
}
