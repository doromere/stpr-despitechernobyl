package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Условие показа варианта ответа в диалоге.
 */
public final class DialogCondition {

    public static final DialogCondition ALWAYS = new Builder().build();

    private final List<String> requiredFlags;
    private final List<String> forbiddenFlags;
    private final List<String> requiredCompletedQuests;
    private final List<String> notCompletedQuests;
    private final List<String> requiredActiveQuests;
    private final List<String> notActiveQuests;
    private final String canStartQuestId;
    private final String readyTurnInQuestId;
    private final String activeQuestId;
    private final Integer activeStageIndex;
    private final String talkStepQuestId;
    private final String hasItemId;
    private final int hasItemCount;
    private final Boolean hasItemStudied;
    private final long minMoney;
    private final TimeOfDayFilter timeOfDay;

    private DialogCondition(Builder b) {
        this.requiredFlags = Collections.unmodifiableList(new ArrayList<>(b.requiredFlags));
        this.forbiddenFlags = Collections.unmodifiableList(new ArrayList<>(b.forbiddenFlags));
        this.requiredCompletedQuests = Collections.unmodifiableList(new ArrayList<>(b.requiredCompletedQuests));
        this.notCompletedQuests = Collections.unmodifiableList(new ArrayList<>(b.notCompletedQuests));
        this.requiredActiveQuests = Collections.unmodifiableList(new ArrayList<>(b.requiredActiveQuests));
        this.notActiveQuests = Collections.unmodifiableList(new ArrayList<>(b.notActiveQuests));
        this.canStartQuestId = b.canStartQuestId == null ? "" : b.canStartQuestId.trim();
        this.readyTurnInQuestId = b.readyTurnInQuestId == null ? "" : b.readyTurnInQuestId.trim();
        this.activeQuestId = b.activeQuestId == null ? "" : b.activeQuestId.trim();
        this.activeStageIndex = b.activeStageIndex;
        this.talkStepQuestId = b.talkStepQuestId == null ? "" : b.talkStepQuestId.trim();
        this.hasItemId = b.hasItemId == null ? "" : b.hasItemId.trim();
        this.hasItemCount = Math.max(1, b.hasItemCount);
        this.hasItemStudied = b.hasItemStudied;
        this.minMoney = Math.max(0L, b.minMoney);
        this.timeOfDay = b.timeOfDay == null ? TimeOfDayFilter.ANY : b.timeOfDay;
    }

    public List<String> getRequiredFlags() {
        return requiredFlags;
    }

    public List<String> getForbiddenFlags() {
        return forbiddenFlags;
    }

    public List<String> getRequiredCompletedQuests() {
        return requiredCompletedQuests;
    }

    public List<String> getNotCompletedQuests() {
        return notCompletedQuests;
    }

    public List<String> getRequiredActiveQuests() {
        return requiredActiveQuests;
    }

    public List<String> getNotActiveQuests() {
        return notActiveQuests;
    }

    public String getCanStartQuestId() {
        return canStartQuestId;
    }

    public String getReadyTurnInQuestId() {
        return readyTurnInQuestId;
    }

    public String getActiveQuestId() {
        return activeQuestId;
    }

    public Integer getActiveStageIndex() {
        return activeStageIndex;
    }

    public String getTalkStepQuestId() {
        return talkStepQuestId;
    }

    public String getHasItemId() {
        return hasItemId;
    }

    public int getHasItemCount() {
        return hasItemCount;
    }

    public Boolean getHasItemStudied() {
        return hasItemStudied;
    }

    public long getMinMoney() {
        return minMoney;
    }

    public TimeOfDayFilter getTimeOfDay() {
        return timeOfDay;
    }

    public static final class Builder {
        private final List<String> requiredFlags = new ArrayList<>();
        private final List<String> forbiddenFlags = new ArrayList<>();
        private final List<String> requiredCompletedQuests = new ArrayList<>();
        private final List<String> notCompletedQuests = new ArrayList<>();
        private final List<String> requiredActiveQuests = new ArrayList<>();
        private final List<String> notActiveQuests = new ArrayList<>();
        private String canStartQuestId = "";
        private String readyTurnInQuestId = "";
        private String activeQuestId = "";
        private Integer activeStageIndex = null;
        private String talkStepQuestId = "";
        private String hasItemId = "";
        private int hasItemCount = 1;
        private Boolean hasItemStudied = null;
        private long minMoney = 0L;
        private TimeOfDayFilter timeOfDay = TimeOfDayFilter.ANY;

        public Builder requiredFlags(List<String> list) {
            this.requiredFlags.clear();
            if (list != null) {
                this.requiredFlags.addAll(list);
            }
            return this;
        }

        public Builder forbiddenFlags(List<String> list) {
            this.forbiddenFlags.clear();
            if (list != null) {
                this.forbiddenFlags.addAll(list);
            }
            return this;
        }

        public Builder requiredCompletedQuests(List<String> list) {
            this.requiredCompletedQuests.clear();
            if (list != null) {
                this.requiredCompletedQuests.addAll(list);
            }
            return this;
        }

        public Builder notCompletedQuests(List<String> list) {
            this.notCompletedQuests.clear();
            if (list != null) {
                this.notCompletedQuests.addAll(list);
            }
            return this;
        }

        public Builder requiredActiveQuests(List<String> list) {
            this.requiredActiveQuests.clear();
            if (list != null) {
                this.requiredActiveQuests.addAll(list);
            }
            return this;
        }

        public Builder notActiveQuests(List<String> list) {
            this.notActiveQuests.clear();
            if (list != null) {
                this.notActiveQuests.addAll(list);
            }
            return this;
        }

        public Builder canStartQuestId(String questId) {
            this.canStartQuestId = questId;
            return this;
        }

        public Builder readyTurnInQuestId(String questId) {
            this.readyTurnInQuestId = questId;
            return this;
        }

        public Builder activeStage(String questId, Integer stageIndex) {
            this.activeQuestId = questId;
            this.activeStageIndex = stageIndex;
            return this;
        }

        public Builder talkStepQuestId(String questId) {
            this.talkStepQuestId = questId;
            return this;
        }

        public Builder hasItem(String itemId, int count, Boolean studied) {
            this.hasItemId = itemId;
            this.hasItemCount = count;
            this.hasItemStudied = studied;
            return this;
        }

        public Builder minMoney(long minMoney) {
            this.minMoney = minMoney;
            return this;
        }

        public Builder timeOfDay(TimeOfDayFilter filter) {
            this.timeOfDay = filter == null ? TimeOfDayFilter.ANY : filter;
            return this;
        }

        public DialogCondition build() {
            return new DialogCondition(this);
        }
    }
}
