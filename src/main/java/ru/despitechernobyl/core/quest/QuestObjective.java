package ru.despitechernobyl.core.quest;

/**
 * Одна цель внутри стадии квеста. Не содержит проверок состояния/прочности предметов.
 */
public final class QuestObjective {

    private final String id;
    private final ObjectiveType type;
    private final String description;
    private final String targetId;
    private final int requiredCount;
    private final Boolean requireStudied;
    private final boolean consume;
    private final AreaPoint area;
    private final boolean hidden;
    private final String requiredItemId;
    private final boolean requireBolt;

    private QuestObjective(Builder b) {
        this.id = b.id == null ? "" : b.id.trim();
        this.type = b.type != null ? b.type : ObjectiveType.COLLECT_ITEM;
        this.description = b.description == null ? "" : b.description;
        this.targetId = b.targetId == null ? "" : b.targetId.trim();
        this.requiredCount = Math.max(1, b.requiredCount);
        this.requireStudied = b.requireStudied;
        this.consume = b.consume;
        this.area = b.area;
        this.hidden = b.hidden;
        this.requiredItemId = b.requiredItemId == null ? "" : b.requiredItemId.trim();
        this.requireBolt = b.requireBolt;
    }

    public String getId() {
        return id;
    }

    public ObjectiveType getType() {
        return type;
    }

    public String getDescription() {
        return description;
    }

    public String getTargetId() {
        return targetId;
    }

    public int getRequiredCount() {
        return requiredCount;
    }

    public Boolean getRequireStudied() {
        return requireStudied;
    }

    public boolean isConsume() {
        return consume;
    }

    public AreaPoint getArea() {
        return area;
    }

    public boolean isHidden() {
        return hidden;
    }

    public String getRequiredItemId() {
        return requiredItemId;
    }

    public boolean isRequireBolt() {
        return requireBolt;
    }

    public static final class Builder {
        private String id = "";
        private final ObjectiveType type;
        private String description = "";
        private String targetId = "";
        private int requiredCount = 1;
        private Boolean requireStudied = null;
        private boolean consume = true;
        private AreaPoint area = null;
        private boolean hidden = false;
        private String requiredItemId = "";
        private boolean requireBolt = false;

        public Builder(ObjectiveType type) {
            this.type = type;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder targetId(String targetId) {
            this.targetId = targetId;
            return this;
        }

        public Builder requiredCount(int requiredCount) {
            this.requiredCount = requiredCount;
            return this;
        }

        public Builder requireStudied(Boolean requireStudied) {
            this.requireStudied = requireStudied;
            return this;
        }

        public Builder consume(boolean consume) {
            this.consume = consume;
            return this;
        }

        public Builder area(AreaPoint area) {
            this.area = area;
            return this;
        }

        public Builder hidden(boolean hidden) {
            this.hidden = hidden;
            return this;
        }

        public Builder requiredItemId(String requiredItemId) {
            this.requiredItemId = requiredItemId;
            return this;
        }

        public Builder requireBolt(boolean requireBolt) {
            this.requireBolt = requireBolt;
            return this;
        }

        public QuestObjective build() {
            return new QuestObjective(this);
        }
    }
}
