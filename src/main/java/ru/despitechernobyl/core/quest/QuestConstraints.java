package ru.despitechernobyl.core.quest;

/**
 * Ограничения и условия провала/прогресса для квеста или отдельной его стадии.
 */
public final class QuestConstraints {

    public static final QuestConstraints NONE = new QuestConstraints(0, false, false, false);

    private final int timeLimitSeconds;
    private final boolean beforeEmissionWave;
    private final boolean nightOnly;
    private final boolean noDeath;

    public QuestConstraints(int timeLimitSeconds, boolean beforeEmissionWave, boolean nightOnly, boolean noDeath) {
        this.timeLimitSeconds = Math.max(0, timeLimitSeconds);
        this.beforeEmissionWave = beforeEmissionWave;
        this.nightOnly = nightOnly;
        this.noDeath = noDeath;
    }

    public int getTimeLimitSeconds() {
        return timeLimitSeconds;
    }

    public boolean isBeforeEmissionWave() {
        return beforeEmissionWave;
    }

    public boolean isNightOnly() {
        return nightOnly;
    }

    public boolean isNoDeath() {
        return noDeath;
    }

    public boolean isEmpty() {
        return timeLimitSeconds <= 0 && !beforeEmissionWave && !nightOnly && !noDeath;
    }

    /** Объединяет ограничения всего квеста и конкретной стадии. */
    public static QuestConstraints combine(QuestConstraints questLevel, QuestConstraints stageLevel) {
        QuestConstraints a = questLevel == null ? NONE : questLevel;
        QuestConstraints b = stageLevel == null ? NONE : stageLevel;
        int timeLimit;
        if (a.timeLimitSeconds > 0 && b.timeLimitSeconds > 0) {
            timeLimit = Math.min(a.timeLimitSeconds, b.timeLimitSeconds);
        } else {
            timeLimit = Math.max(a.timeLimitSeconds, b.timeLimitSeconds);
        }
        return new QuestConstraints(
                timeLimit,
                a.beforeEmissionWave || b.beforeEmissionWave,
                a.nightOnly || b.nightOnly,
                a.noDeath || b.noDeath
        );
    }
}
