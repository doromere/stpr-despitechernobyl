package ru.despitechernobyl.core.quest;

import java.util.Arrays;

/**
 * Прогресс игрока по одному активному квесту.
 */
public final class QuestProgress {

    private final String questId;
    private int stageIndex;
    private int[] counts;
    private boolean[] flags;
    private long startedEpochSec;
    private long stageDeadlineEpochSec;

    public QuestProgress(String questId, int stageIndex, int objectiveCount, long startedEpochSec, long stageDeadlineEpochSec) {
        this.questId = questId;
        this.stageIndex = Math.max(0, stageIndex);
        int len = Math.max(0, objectiveCount);
        this.counts = new int[len];
        this.flags = new boolean[len];
        this.startedEpochSec = startedEpochSec;
        this.stageDeadlineEpochSec = Math.max(0L, stageDeadlineEpochSec);
    }

    public QuestProgress(String questId, int stageIndex, int[] counts, boolean[] flags,
                         long startedEpochSec, long stageDeadlineEpochSec) {
        this.questId = questId;
        this.stageIndex = Math.max(0, stageIndex);
        int len = Math.max(counts == null ? 0 : counts.length, flags == null ? 0 : flags.length);
        this.counts = new int[len];
        this.flags = new boolean[len];
        if (counts != null) {
            System.arraycopy(counts, 0, this.counts, 0, counts.length);
        }
        if (flags != null) {
            System.arraycopy(flags, 0, this.flags, 0, flags.length);
        }
        this.startedEpochSec = startedEpochSec;
        this.stageDeadlineEpochSec = Math.max(0L, stageDeadlineEpochSec);
    }

    public String getQuestId() {
        return questId;
    }

    public int getStageIndex() {
        return stageIndex;
    }

    public void setStageIndex(int stageIndex, int objectiveCount, long deadlineEpochSec) {
        this.stageIndex = Math.max(0, stageIndex);
        int len = Math.max(0, objectiveCount);
        this.counts = new int[len];
        this.flags = new boolean[len];
        this.stageDeadlineEpochSec = Math.max(0L, deadlineEpochSec);
    }

    public void ensureSize(int objectiveCount) {
        int need = Math.max(0, objectiveCount);
        if (counts.length != need) {
            counts = Arrays.copyOf(counts, need);
            flags = Arrays.copyOf(flags, need);
        }
    }

    public int getObjectiveArraySize() {
        return counts.length;
    }

    public int getCount(int index) {
        return index >= 0 && index < counts.length ? counts[index] : 0;
    }

    public void setCount(int index, int value) {
        if (index >= 0) {
            if (index >= counts.length) {
                ensureSize(index + 1);
            }
            counts[index] = Math.max(0, value);
        }
    }

    public void incrementCount(int index, int delta, int max) {
        if (index >= 0 && delta > 0) {
            int cur = getCount(index);
            int next = max > 0 ? Math.min(max, cur + delta) : cur + delta;
            setCount(index, next);
        }
    }

    public boolean getFlag(int index) {
        return index >= 0 && index < flags.length && flags[index];
    }

    public void setFlag(int index, boolean value) {
        if (index >= 0) {
            if (index >= flags.length) {
                ensureSize(index + 1);
            }
            flags[index] = value;
        }
    }

    public long getStartedEpochSec() {
        return startedEpochSec;
    }

    public long getStageDeadlineEpochSec() {
        return stageDeadlineEpochSec;
    }

    public void setStageDeadlineEpochSec(long deadlineEpochSec) {
        this.stageDeadlineEpochSec = Math.max(0L, deadlineEpochSec);
    }

    public QuestProgress copy() {
        return new QuestProgress(questId, stageIndex, counts, flags, startedEpochSec, stageDeadlineEpochSec);
    }
}
