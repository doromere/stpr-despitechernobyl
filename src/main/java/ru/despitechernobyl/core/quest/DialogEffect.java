package ru.despitechernobyl.core.quest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Действия, выполняемые сервером при выборе варианта ответа в диалоге.
 */
public final class DialogEffect {

    public static final DialogEffect NONE = new Builder().build();

    private final List<String> setFlags;
    private final List<String> clearFlags;
    private final String startQuestId;
    private final String completeQuestId;
    private final String advanceTalkQuestId;
    private final String takeItemId;
    private final int takeItemCount;
    private final Boolean takeItemStudied;
    private final String giveItemId;
    private final int giveItemCount;
    private final long giveMoney;
    private final long takeMoney;
    private final String serviceAction;
    private final String nextNodeId;
    private final String playSceneId;

    private DialogEffect(Builder b) {
        this.setFlags = Collections.unmodifiableList(new ArrayList<>(b.setFlags));
        this.clearFlags = Collections.unmodifiableList(new ArrayList<>(b.clearFlags));
        this.startQuestId = norm(b.startQuestId);
        this.completeQuestId = norm(b.completeQuestId);
        this.advanceTalkQuestId = norm(b.advanceTalkQuestId);
        this.takeItemId = norm(b.takeItemId);
        this.takeItemCount = Math.max(0, b.takeItemCount);
        this.takeItemStudied = b.takeItemStudied;
        this.giveItemId = norm(b.giveItemId);
        this.giveItemCount = Math.max(0, b.giveItemCount);
        this.giveMoney = Math.max(0L, b.giveMoney);
        this.takeMoney = Math.max(0L, b.takeMoney);
        this.serviceAction = norm(b.serviceAction);
        this.nextNodeId = norm(b.nextNodeId);
        this.playSceneId = norm(b.playSceneId);
    }

    private static String norm(String raw) {
        return raw == null ? "" : raw.trim();
    }

    public List<String> getSetFlags() {
        return setFlags;
    }

    public List<String> getClearFlags() {
        return clearFlags;
    }

    public String getStartQuestId() {
        return startQuestId;
    }

    public String getCompleteQuestId() {
        return completeQuestId;
    }

    public String getAdvanceTalkQuestId() {
        return advanceTalkQuestId;
    }

    public String getTakeItemId() {
        return takeItemId;
    }

    public int getTakeItemCount() {
        return takeItemCount;
    }

    public Boolean getTakeItemStudied() {
        return takeItemStudied;
    }

    public String getGiveItemId() {
        return giveItemId;
    }

    public int getGiveItemCount() {
        return giveItemCount;
    }

    public long getGiveMoney() {
        return giveMoney;
    }

    public long getTakeMoney() {
        return takeMoney;
    }

    public String getServiceAction() {
        return serviceAction;
    }

    public String getNextNodeId() {
        return nextNodeId;
    }

    public String getPlaySceneId() {
        return playSceneId;
    }

    public static final class Builder {
        private final List<String> setFlags = new ArrayList<>();
        private final List<String> clearFlags = new ArrayList<>();
        private String startQuestId = "";
        private String completeQuestId = "";
        private String advanceTalkQuestId = "";
        private String takeItemId = "";
        private int takeItemCount = 0;
        private Boolean takeItemStudied = null;
        private String giveItemId = "";
        private int giveItemCount = 0;
        private long giveMoney = 0L;
        private long takeMoney = 0L;
        private String serviceAction = "";
        private String nextNodeId = "";
        private String playSceneId = "";

        public Builder setFlags(List<String> list) {
            this.setFlags.clear();
            if (list != null) {
                this.setFlags.addAll(list);
            }
            return this;
        }

        public Builder clearFlags(List<String> list) {
            this.clearFlags.clear();
            if (list != null) {
                this.clearFlags.addAll(list);
            }
            return this;
        }

        public Builder startQuestId(String questId) {
            this.startQuestId = questId;
            return this;
        }

        public Builder completeQuestId(String questId) {
            this.completeQuestId = questId;
            return this;
        }

        public Builder advanceTalkQuestId(String questId) {
            this.advanceTalkQuestId = questId;
            return this;
        }

        public Builder takeItem(String itemId, int count, Boolean studied) {
            this.takeItemId = itemId;
            this.takeItemCount = count;
            this.takeItemStudied = studied;
            return this;
        }

        public Builder giveItem(String itemId, int count) {
            this.giveItemId = itemId;
            this.giveItemCount = count;
            return this;
        }

        public Builder giveMoney(long amount) {
            this.giveMoney = amount;
            return this;
        }

        public Builder takeMoney(long amount) {
            this.takeMoney = amount;
            return this;
        }

        public Builder serviceAction(String serviceAction) {
            this.serviceAction = serviceAction;
            return this;
        }

        public Builder nextNodeId(String nextNodeId) {
            this.nextNodeId = nextNodeId;
            return this;
        }

        public Builder playSceneId(String playSceneId) {
            this.playSceneId = playSceneId;
            return this;
        }

        public DialogEffect build() {
            return new DialogEffect(this);
        }
    }
}
