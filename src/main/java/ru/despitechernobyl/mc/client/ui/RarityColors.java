package ru.despitechernobyl.mc.client.ui;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.mc.item.ItemBase;

/** Цвета редкости в окнах инвентаря (ARGB без прозрачности). Обычные предметы остаются серыми, как раньше. */
public final class RarityColors {

    private static final Map<String, Rarity> CACHE = new HashMap<>();

    private RarityColors() {
    }

    /** Цвет подсветки редкости. */
    public static int color(Rarity rarity) {
        switch (rarity) {
            case UNCOMMON:
                return 0xFF5CB85C; // зелёный
            case RARE:
                return 0xFF4A90E2; // синий
            case EPIC:
                return 0xFFB06AE0; // фиолетовый
            case COMMON:
            default:
                return 0xFF9A9A9A; // серый
        }
    }

    /** Смешивает два цвета: {@code share} доля первого (0..1). Прозрачность результата полная. */
    public static int mix(int a, int b, double share) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * share + ((b >> 16) & 0xFF) * (1 - share));
        int g = (int) Math.round(((a >> 8) & 0xFF) * share + ((b >> 8) & 0xFF) * (1 - share));
        int bl = (int) Math.round((a & 0xFF) * share + (b & 0xFF) * (1 - share));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Цвет с заданной прозрачностью (0..255). */
    public static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    /** Редкость предмета по id; предметы не из мода и неизвестные считаются обычными. */
    public static Rarity of(String itemId) {
        Rarity cached = CACHE.get(itemId);
        if (cached == null) {
            Item item = Item.REGISTRY.getObject(new ResourceLocation(itemId));
            cached = item instanceof ItemBase ? ((ItemBase) item).getModRarity() : Rarity.COMMON;
            CACHE.put(itemId, cached);
        }
        return cached;
    }
}
