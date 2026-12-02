package ru.despitechernobyl.core.npc;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Текущий запас товаров у конкретного NPC в мире: отслеживает остатки и обновление по таймеру / после выброса.
 */
public final class TraderStockState {

    public static final long TICKS_PER_MINUTE = 1200L;

    private final Map<Integer, Integer> remainingByIndex = new LinkedHashMap<>();
    private long lastRestockTick = -1L;
    private int lastEmissionCount = -1;

    public TraderStockState() {
    }

    public TraderStockState(long lastRestockTick, int lastEmissionCount, Map<Integer, Integer> remainingByIndex) {
        this.lastRestockTick = lastRestockTick;
        this.lastEmissionCount = lastEmissionCount;
        if (remainingByIndex != null) {
            this.remainingByIndex.putAll(remainingByIndex);
        }
    }

    public long getLastRestockTick() {
        return lastRestockTick;
    }

    public int getLastEmissionCount() {
        return lastEmissionCount;
    }

    public Map<Integer, Integer> getRemainingByIndex() {
        return Collections.unmodifiableMap(remainingByIndex);
    }

    /** Проверяет, пора ли обновить склад (первое открытие, истёк таймер или прошёл выброс). */
    public boolean restockIfNeeded(TraderProfile profile, long worldTime, int emissionCount) {
        if (profile == null) {
            return false;
        }
        boolean firstInit = lastRestockTick < 0L;
        boolean timerExpired = profile.getRestockMinutes() > 0
                && worldTime - lastRestockTick >= (long) profile.getRestockMinutes() * TICKS_PER_MINUTE;
        boolean emissionPassed = profile.isRestockOnEmission() && lastEmissionCount != emissionCount;
        if (firstInit || timerExpired || emissionPassed) {
            forceRestock(profile, worldTime, emissionCount);
            return true;
        }
        return false;
    }

    /** Принудительно заполняет склад по лимитам профиля. */
    public void forceRestock(TraderProfile profile, long worldTime, int emissionCount) {
        remainingByIndex.clear();
        if (profile != null) {
            List<TraderOffer> offers = profile.getOffers();
            for (int i = 0; i < offers.size(); i++) {
                TraderOffer offer = offers.get(i);
                if (offer.hasLimitedStock()) {
                    remainingByIndex.put(i, offer.getMaxStock());
                }
            }
        }
        this.lastRestockTick = Math.max(0L, worldTime);
        this.lastEmissionCount = emissionCount;
    }

    /** Остаток товара по индексу ({@link TraderOffer#UNLIMITED_STOCK}, если лимит не задан). */
    public int remaining(int index, TraderOffer offer) {
        if (offer == null || !offer.hasLimitedStock()) {
            return TraderOffer.UNLIMITED_STOCK;
        }
        Integer val = remainingByIndex.get(index);
        return val == null ? offer.getMaxStock() : Math.max(0, val);
    }

    public boolean canBuy(int index, TraderOffer offer, int quantity) {
        if (offer == null || quantity <= 0) {
            return false;
        }
        if (!offer.hasLimitedStock()) {
            return true;
        }
        return remaining(index, offer) >= quantity;
    }

    public boolean consume(int index, TraderOffer offer, int quantity) {
        if (!canBuy(index, offer, quantity)) {
            return false;
        }
        if (offer.hasLimitedStock()) {
            remainingByIndex.put(index, remaining(index, offer) - quantity);
        }
        return true;
    }
}
