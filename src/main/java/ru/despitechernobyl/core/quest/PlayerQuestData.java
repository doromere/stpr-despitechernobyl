package ru.despitechernobyl.core.quest;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Состояние всех квестов, выполнений, кулдаунов и сюжетных флагов одного игрока.
 */
public final class PlayerQuestData {

    private final Map<String, QuestProgress> active = new LinkedHashMap<>();
    private final Map<String, Long> completedAtEpochSec = new LinkedHashMap<>();
    private final Set<String> flags = new LinkedHashSet<>();
    private String trackedQuestId = "";

    public Map<String, QuestProgress> getActive() {
        return Collections.unmodifiableMap(active);
    }

    public QuestProgress getActive(String questId) {
        return questId == null ? null : active.get(questId);
    }

    public boolean isActive(String questId) {
        return questId != null && active.containsKey(questId);
    }

    public Map<String, Long> getCompletedAtEpochSec() {
        return Collections.unmodifiableMap(completedAtEpochSec);
    }

    public boolean isCompleted(String questId) {
        return questId != null && completedAtEpochSec.containsKey(questId);
    }

    public Long completedTime(String questId) {
        return questId == null ? null : completedAtEpochSec.get(questId);
    }

    public Set<String> getFlags() {
        return Collections.unmodifiableSet(flags);
    }

    public boolean hasFlag(String flag) {
        return flag != null && flags.contains(flag);
    }

    public void setFlag(String flag) {
        if (flag != null && !flag.trim().isEmpty()) {
            flags.add(flag.trim());
        }
    }

    public void clearFlag(String flag) {
        if (flag != null) {
            flags.remove(flag.trim());
        }
    }

    public String getTrackedQuestId() {
        return trackedQuestId;
    }

    public void setTrackedQuestId(String questId) {
        String id = questId == null ? "" : questId.trim();
        this.trackedQuestId = active.containsKey(id) ? id : "";
    }

    public void putActive(QuestProgress progress) {
        if (progress != null && progress.getQuestId() != null && !progress.getQuestId().isEmpty()) {
            active.put(progress.getQuestId(), progress);
        }
    }

    public QuestProgress removeActive(String questId) {
        QuestProgress removed = questId == null ? null : active.remove(questId);
        if (trackedQuestId.equals(questId)) {
            trackedQuestId = "";
        }
        return removed;
    }

    public void markCompleted(String questId, long epochSec) {
        if (questId != null && !questId.isEmpty()) {
            completedAtEpochSec.put(questId, epochSec);
        }
    }

    public void removeCompleted(String questId) {
        if (questId != null) {
            completedAtEpochSec.remove(questId);
        }
    }

    public void clearAll() {
        active.clear();
        completedAtEpochSec.clear();
        flags.clear();
        trackedQuestId = "";
    }

    public long cooldownRemainingSec(QuestDefinition def, long nowEpochSec) {
        if (def == null) {
            return 0L;
        }
        Long doneAt = completedAtEpochSec.get(def.getId());
        if (doneAt == null || !def.isRepeatable() || def.getCooldownSeconds() <= 0) {
            return 0L;
        }
        long elapsed = Math.max(0L, nowEpochSec - doneAt);
        return Math.max(0L, (long) def.getCooldownSeconds() - elapsed);
    }

    /** Подбирает сюжетный или первый активный квест для трекера, если текущий сброшен. */
    public void ensureValidTracked(QuestCatalog catalog) {
        if (!trackedQuestId.isEmpty() && active.containsKey(trackedQuestId)) {
            return;
        }
        trackedQuestId = "";
        if (active.isEmpty()) {
            return;
        }
        if (catalog != null) {
            for (String id : active.keySet()) {
                QuestDefinition def = catalog.quest(id);
                if (def != null && def.getCategory() == QuestCategory.MAIN) {
                    trackedQuestId = id;
                    return;
                }
            }
        }
        trackedQuestId = active.keySet().iterator().next();
    }

    public PlayerQuestData copy() {
        PlayerQuestData out = new PlayerQuestData();
        for (Map.Entry<String, QuestProgress> e : active.entrySet()) {
            out.active.put(e.getKey(), e.getValue().copy());
        }
        out.completedAtEpochSec.putAll(completedAtEpochSec);
        out.flags.addAll(flags);
        out.trackedQuestId = trackedQuestId;
        return out;
    }
}
