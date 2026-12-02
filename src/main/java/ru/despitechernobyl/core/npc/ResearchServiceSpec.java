package ru.despitechernobyl.core.npc;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.artifact.ArtifactSpec;

/**
 * Настройки услуги изучения артефактов у НПС-учёного: цена по редкости артефакта и общий множитель.
 * Это правила (ядро): без Minecraft.
 */
public final class ResearchServiceSpec {

    public static final long DEFAULT_COMMON_PRICE = 300L;
    public static final long DEFAULT_UNCOMMON_PRICE = 600L;
    public static final long DEFAULT_RARE_PRICE = 1200L;
    public static final long DEFAULT_EPIC_PRICE = 2500L;

    public static final ResearchServiceSpec DEFAULT = new ResearchServiceSpec(1.0, defaultPrices());

    private final double priceMultiplier;
    private final Map<Rarity, Long> rarityPrices;

    public ResearchServiceSpec(double priceMultiplier, Map<Rarity, Long> rarityPrices) {
        this.priceMultiplier = Double.isNaN(priceMultiplier) || priceMultiplier < 0.0 ? 1.0 : priceMultiplier;
        EnumMap<Rarity, Long> map = defaultPrices();
        if (rarityPrices != null) {
            for (Map.Entry<Rarity, Long> e : rarityPrices.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    map.put(e.getKey(), Math.max(0L, e.getValue()));
                }
            }
        }
        this.rarityPrices = Collections.unmodifiableMap(map);
    }

    public static EnumMap<Rarity, Long> defaultPrices() {
        EnumMap<Rarity, Long> map = new EnumMap<>(Rarity.class);
        map.put(Rarity.COMMON, DEFAULT_COMMON_PRICE);
        map.put(Rarity.UNCOMMON, DEFAULT_UNCOMMON_PRICE);
        map.put(Rarity.RARE, DEFAULT_RARE_PRICE);
        map.put(Rarity.EPIC, DEFAULT_EPIC_PRICE);
        return map;
    }

    public double getPriceMultiplier() {
        return priceMultiplier;
    }

    public Map<Rarity, Long> getRarityPrices() {
        return rarityPrices;
    }

    public long basePrice(Rarity rarity) {
        Rarity r = rarity == null ? Rarity.COMMON : rarity;
        Long base = rarityPrices.get(r);
        return base == null ? DEFAULT_COMMON_PRICE : base;
    }

    /** Итоговая цена мгновенного изучения артефакта данной редкости. */
    public long priceFor(ArtifactSpec artifact) {
        Rarity rarity = artifact == null ? Rarity.COMMON : artifact.getRarity();
        long base = basePrice(rarity);
        return Math.max(0L, Math.round(base * priceMultiplier));
    }

    public ResearchServiceSpec withPriceMultiplier(double nextMultiplier) {
        return new ResearchServiceSpec(nextMultiplier, rarityPrices);
    }
}
