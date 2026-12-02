package ru.despitechernobyl.core.npc;

import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;

/**
 * Позиция скупки у НПС-скупщика: какой предмет принимается, категория и базовая цена за 1 шт.
 * Правило проекта (2026-11-25): обычный износ предмета цену скупки не снижает;
 * снижение цены заложено только для изученных артефактов с низкой «эффективностью» (задача M4).
 */
public final class BuybackOffer {

    public static final String DEFAULT_CATEGORY = "junk";

    private final String itemId;
    private final long unitPrice;
    private final String category;

    public BuybackOffer(String itemId, long unitPrice, String category) {
        if (itemId == null || itemId.trim().isEmpty()) {
            throw new IllegalArgumentException("itemId must not be empty");
        }
        this.itemId = itemId.trim();
        this.unitPrice = Math.max(1L, unitPrice);
        this.category = category == null || category.trim().isEmpty() ? DEFAULT_CATEGORY : category.trim();
    }

    public String getItemId() {
        return itemId;
    }

    public long getUnitPrice() {
        return unitPrice;
    }

    public String getCategory() {
        return category;
    }

    /**
     * Цена скупки за 1 шт. с учётом правила об износе:
     * обычный износ не влияет на цену; снижение срабатывает только у изученного артефакта
     * пропорционально его эффективности (0..100%).
     */
    public long unitPriceFor(boolean isArtifact, boolean artifactStudied, float artifactEfficiencyPercent) {
        if (!isArtifact || !artifactStudied) {
            return unitPrice;
        }
        double effFactor = Math.max(0.0, Math.min(100.0, artifactEfficiencyPercent)) / 100.0;
        return Math.max(1L, Math.round(unitPrice * effFactor));
    }

    /**
     * Цена скупки 1 шт. для конкретной стопки из инвентаря.
     * Пока механика изучения артефактов (M4) не введена, артефакт считается неизученным (полная цена).
     */
    public long unitPriceFor(PlacedItem item) {
        if (item == null) {
            return unitPrice;
        }
        boolean isArtifact = item.getSpec().isArtifact();
        ItemState state = item.getState();
        return unitPriceFor(isArtifact, state.isStudied(), state.getEfficiency());
    }

    /** Итоговая выплата за {@code quantity} штук с защитой от переполнения long. */
    public static long totalPrice(long effectiveUnitPrice, int quantity) {
        if (effectiveUnitPrice <= 0L || quantity <= 0) {
            return 0L;
        }
        if (effectiveUnitPrice > Long.MAX_VALUE / quantity) {
            return Long.MAX_VALUE;
        }
        return effectiveUnitPrice * quantity;
    }
}
