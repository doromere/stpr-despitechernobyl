package ru.despitechernobyl.core.npc;

/**
 * Одна товарная позиция у торговца: предмет, количество за одну покупку, базовая цена, лимит запаса и категория.
 */
public final class TraderOffer {

    public static final int UNLIMITED_STOCK = -1;

    private final String itemId;
    private final int count;
    private final long basePrice;
    private final int maxStock;
    private final String category;

    public TraderOffer(String itemId, int count, long basePrice, int maxStock, String category) {
        if (itemId == null || itemId.trim().isEmpty()) {
            throw new IllegalArgumentException("itemId must not be empty");
        }
        this.itemId = itemId.trim();
        this.count = Math.max(1, count);
        this.basePrice = Math.max(1L, basePrice);
        this.maxStock = maxStock < 0 ? UNLIMITED_STOCK : maxStock;
        this.category = category == null || category.trim().isEmpty() ? "misc" : category.trim();
    }

    public String getItemId() {
        return itemId;
    }

    public int getCount() {
        return count;
    }

    public long getBasePrice() {
        return basePrice;
    }

    public int getMaxStock() {
        return maxStock;
    }

    public boolean hasLimitedStock() {
        return maxStock >= 0;
    }

    public String getCategory() {
        return category;
    }

    /** Итоговая цена за одну единицу предложения с учётом коэффициентов торговца и категории. */
    public long effectivePrice(TraderProfile profile) {
        if (profile == null) {
            return basePrice;
        }
        double mult = profile.getBuyMultiplier() * profile.categoryMultiplier(category);
        return Math.max(1L, Math.round(basePrice * mult));
    }

    /** Цена за {@code quantity} покупок с защитой от переполнения long. */
    public long totalPrice(TraderProfile profile, int quantity) {
        if (quantity <= 0) {
            return 0L;
        }
        long unit = effectivePrice(profile);
        if (unit > Long.MAX_VALUE / quantity) {
            return Long.MAX_VALUE;
        }
        return unit * quantity;
    }
}
