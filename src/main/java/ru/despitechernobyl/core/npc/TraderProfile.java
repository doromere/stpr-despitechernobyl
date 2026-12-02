package ru.despitechernobyl.core.npc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Профиль NPC-торговца, скупщика, техника или медика: роль, имя, приветствие, товары/скупка/ремонт, коэффициенты и обновление склада.
 */
public final class TraderProfile {

    private final String id;
    private final NpcRole role;
    private final String displayName;
    private final String roleLabel;
    private final String greeting;
    private final String dialogId;
    private final int restockMinutes;
    private final boolean restockOnEmission;
    private final double buyMultiplier;
    private final Map<String, Double> categoryMultipliers;
    private final double sellMultiplier;
    private final float minSellCondition;
    private final MedicServiceSpec medic;
    private final RepairServiceSpec repair;
    private final ResearchServiceSpec research;
    private final List<TraderOffer> offers;
    private final List<BuybackOffer> buybackOffers;

    private TraderProfile(Builder b) {
        this.id = b.id;
        this.role = b.role != null ? b.role : NpcRole.TRADER;
        this.displayName = b.displayName;
        this.roleLabel = b.roleLabel;
        this.greeting = b.greeting;
        this.dialogId = b.dialogId == null ? "" : b.dialogId.trim();
        this.restockMinutes = Math.max(0, b.restockMinutes);
        this.restockOnEmission = b.restockOnEmission;
        this.buyMultiplier = Math.max(0.05, b.buyMultiplier);
        this.categoryMultipliers = Collections.unmodifiableMap(new LinkedHashMap<>(b.categoryMultipliers));
        this.sellMultiplier = Math.max(0.0, b.sellMultiplier);
        this.minSellCondition = Math.max(0.0F, Math.min(100.0F, b.minSellCondition));
        this.medic = b.medic != null ? b.medic : MedicServiceSpec.DISABLED;
        this.repair = b.repair != null ? b.repair : RepairServiceSpec.DEFAULT;
        this.research = b.research != null ? b.research : ResearchServiceSpec.DEFAULT;
        this.offers = Collections.unmodifiableList(new ArrayList<>(b.offers));
        this.buybackOffers = Collections.unmodifiableList(new ArrayList<>(b.buybackOffers));
    }

    public String getId() {
        return id;
    }

    public NpcRole getRole() {
        return role;
    }

    public boolean isBuyer() {
        return role == NpcRole.BUYER;
    }

    public boolean isTrader() {
        return role == NpcRole.TRADER;
    }

    public boolean isTechnician() {
        return role == NpcRole.TECHNICIAN;
    }

    public boolean isScientist() {
        return role == NpcRole.SCIENTIST;
    }

    public boolean isQuestGiver() {
        return role == NpcRole.QUEST_GIVER;
    }

    public String getDialogId() {
        return dialogId;
    }

    public boolean hasDialog() {
        return !dialogId.isEmpty();
    }

    /** Строгое разделение ролей: товары продают торговец и техник (материалы/ремнаборы); скупщик и учёный магазин не держат. */
    public boolean canSellGoods() {
        return role == NpcRole.TRADER || role == NpcRole.TECHNICIAN;
    }

    public boolean canBuyFromPlayer() {
        return role == NpcRole.BUYER;
    }

    public boolean canRepair() {
        return role == NpcRole.TECHNICIAN;
    }

    public boolean canResearchArtifacts() {
        return role == NpcRole.SCIENTIST;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getRoleLabel() {
        return roleLabel;
    }

    public String getGreeting() {
        return greeting;
    }

    public int getRestockMinutes() {
        return restockMinutes;
    }

    public boolean isRestockOnEmission() {
        return restockOnEmission;
    }

    public double getBuyMultiplier() {
        return buyMultiplier;
    }

    public Map<String, Double> getCategoryMultipliers() {
        return categoryMultipliers;
    }

    public double categoryMultiplier(String category) {
        if (category == null) {
            return 1.0;
        }
        Double m = categoryMultipliers.get(category);
        return m == null ? 1.0 : Math.max(0.05, m);
    }

    public double getSellMultiplier() {
        return sellMultiplier;
    }

    public float getMinSellCondition() {
        return minSellCondition;
    }

    public MedicServiceSpec getMedic() {
        return medic;
    }

    public RepairServiceSpec getRepair() {
        return repair;
    }

    public ResearchServiceSpec getResearch() {
        return research;
    }

    public List<TraderOffer> getOffers() {
        return offers;
    }

    public List<BuybackOffer> getBuybackOffers() {
        return buybackOffers;
    }

    /** Находит правило скупки по id предмета или null, если скупщик этот предмет не берёт. */
    public BuybackOffer findBuyback(String itemId) {
        if (role != NpcRole.BUYER || itemId == null) {
            return null;
        }
        for (BuybackOffer offer : buybackOffers) {
            if (offer.getItemId().equals(itemId)) {
                return offer;
            }
        }
        return null;
    }

    /**
     * Расчёт цены скупки с учётом состояния % (задел под следующий этап скупки).
     * Возвращает 0, если предмет сломан ниже {@code minSellCondition}.
     */
    public long sellPrice(long baseValue, String category, float conditionPercent) {
        if (baseValue <= 0L || sellMultiplier <= 0.0 || conditionPercent < minSellCondition) {
            return 0L;
        }
        double condFactor = Math.max(0.0, Math.min(100.0, conditionPercent)) / 100.0;
        double catMult = categoryMultiplier(category);
        return Math.max(1L, Math.round(baseValue * sellMultiplier * catMult * condFactor));
    }

    public Builder toBuilder() {
        return new Builder(id)
                .role(role)
                .displayName(displayName)
                .roleLabel(roleLabel)
                .greeting(greeting)
                .dialogId(dialogId)
                .restockMinutes(restockMinutes)
                .restockOnEmission(restockOnEmission)
                .buyMultiplier(buyMultiplier)
                .categoryMultipliers(categoryMultipliers)
                .sellMultiplier(sellMultiplier)
                .minSellCondition(minSellCondition)
                .medic(medic)
                .repair(repair)
                .research(research)
                .offers(offers)
                .buybackOffers(buybackOffers);
    }

    public static final class Builder {
        private String id;
        private NpcRole role = NpcRole.TRADER;
        private String displayName = "Торговец";
        private String roleLabel = "Торговец";
        private String greeting = "Заходи, не стой на пороге. Что интересует?";
        private String dialogId = "";
        private int restockMinutes = 30;
        private boolean restockOnEmission = true;
        private double buyMultiplier = 1.0;
        private final Map<String, Double> categoryMultipliers = new LinkedHashMap<>();
        private double sellMultiplier = 0.5;
        private float minSellCondition = 20.0F;
        private MedicServiceSpec medic = MedicServiceSpec.DISABLED;
        private RepairServiceSpec repair = RepairServiceSpec.DEFAULT;
        private ResearchServiceSpec research = ResearchServiceSpec.DEFAULT;
        private final List<TraderOffer> offers = new ArrayList<>();
        private final List<BuybackOffer> buybackOffers = new ArrayList<>();

        public Builder(String id) {
            this.id = id == null || id.trim().isEmpty() ? "custom" : id.trim();
        }

        public Builder role(NpcRole role) {
            if (role != null) {
                this.role = role;
            }
            return this;
        }

        public Builder id(String id) {
            if (id != null && !id.trim().isEmpty()) {
                this.id = id.trim();
            }
            return this;
        }

        public Builder displayName(String displayName) {
            if (displayName != null) {
                this.displayName = displayName;
            }
            return this;
        }

        public Builder roleLabel(String roleLabel) {
            if (roleLabel != null) {
                this.roleLabel = roleLabel;
            }
            return this;
        }

        public Builder greeting(String greeting) {
            if (greeting != null) {
                this.greeting = greeting;
            }
            return this;
        }

        public Builder dialogId(String dialogId) {
            this.dialogId = dialogId == null ? "" : dialogId.trim();
            return this;
        }

        public Builder restockMinutes(int restockMinutes) {
            this.restockMinutes = restockMinutes;
            return this;
        }

        public Builder restockOnEmission(boolean restockOnEmission) {
            this.restockOnEmission = restockOnEmission;
            return this;
        }

        public Builder buyMultiplier(double buyMultiplier) {
            this.buyMultiplier = buyMultiplier;
            return this;
        }

        public Builder categoryMultipliers(Map<String, Double> mults) {
            this.categoryMultipliers.clear();
            if (mults != null) {
                this.categoryMultipliers.putAll(mults);
            }
            return this;
        }

        public Builder categoryMultiplier(String category, double mult) {
            if (category != null && !category.trim().isEmpty()) {
                this.categoryMultipliers.put(category.trim(), mult);
            }
            return this;
        }

        public Builder sellMultiplier(double sellMultiplier) {
            this.sellMultiplier = sellMultiplier;
            return this;
        }

        public Builder minSellCondition(float minSellCondition) {
            this.minSellCondition = minSellCondition;
            return this;
        }

        public Builder medic(MedicServiceSpec medic) {
            this.medic = medic != null ? medic : MedicServiceSpec.DISABLED;
            return this;
        }

        public Builder repair(RepairServiceSpec repair) {
            this.repair = repair != null ? repair : RepairServiceSpec.DEFAULT;
            return this;
        }

        public Builder research(ResearchServiceSpec research) {
            this.research = research != null ? research : ResearchServiceSpec.DEFAULT;
            return this;
        }

        public Builder offers(List<TraderOffer> offers) {
            this.offers.clear();
            if (offers != null) {
                this.offers.addAll(offers);
            }
            return this;
        }

        public Builder addOffer(TraderOffer offer) {
            if (offer != null) {
                this.offers.add(offer);
            }
            return this;
        }

        public Builder buybackOffers(List<BuybackOffer> list) {
            this.buybackOffers.clear();
            if (list != null) {
                this.buybackOffers.addAll(list);
            }
            return this;
        }

        public Builder addBuybackOffer(BuybackOffer offer) {
            if (offer != null) {
                this.buybackOffers.add(offer);
            }
            return this;
        }

        public TraderProfile build() {
            return new TraderProfile(this);
        }
    }
}
