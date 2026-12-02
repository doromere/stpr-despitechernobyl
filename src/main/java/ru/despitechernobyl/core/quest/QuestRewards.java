package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Награда за завершение квеста: рубли, предметы и изменения флагов игрока.
 */
public final class QuestRewards {

    public static final QuestRewards EMPTY = new QuestRewards(0L, Collections.<RewardItem>emptyList(),
            Collections.<String>emptyList(), Collections.<String>emptyList());

    public static final class RewardItem {
        private final String itemId;
        private final int count;
        private final Boolean studied;
        private final float efficiency;

        public RewardItem(String itemId, int count) {
            this(itemId, count, null, 0.0F);
        }

        public RewardItem(String itemId, int count, Boolean studied, float efficiency) {
            this.itemId = itemId == null ? "" : itemId.trim();
            this.count = Math.max(1, count);
            this.studied = studied;
            this.efficiency = Math.max(0.0F, Math.min(100.0F, efficiency));
        }

        public String getItemId() {
            return itemId;
        }

        public int getCount() {
            return count;
        }

        public Boolean getStudied() {
            return studied;
        }

        public float getEfficiency() {
            return efficiency;
        }
    }

    private final long money;
    private final List<RewardItem> items;
    private final List<String> setFlags;
    private final List<String> clearFlags;

    public QuestRewards(long money, List<RewardItem> items, List<String> setFlags, List<String> clearFlags) {
        this.money = Math.max(0L, money);
        this.items = items == null
                ? Collections.<RewardItem>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(items));
        this.setFlags = setFlags == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(setFlags));
        this.clearFlags = clearFlags == null
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<>(clearFlags));
    }

    public long getMoney() {
        return money;
    }

    public List<RewardItem> getItems() {
        return items;
    }

    public List<String> getSetFlags() {
        return setFlags;
    }

    public List<String> getClearFlags() {
        return clearFlags;
    }
}
