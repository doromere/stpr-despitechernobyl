package ru.despitechernobyl.mc.init;

import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.item.ItemBase;
import ru.despitechernobyl.mc.item.ItemFoodBase;
import ru.despitechernobyl.core.Rarity;

/**
 * Все предметы мода. Чтобы добавить новый предмет:
 * 1) объяви поле ниже, 2) добавь его в registerItems, 3) добавь json-модель и текстуру,
 * 4) добавь перевод в lang-файлы, 5) (по желанию) вставь в таблицу лута.
 * Подробно: docs/05-how-to-add-content.md
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ModItems {

    // --- Обычные ---
    public static final Item BANDAGE = new ItemBase("bandage", Rarity.COMMON);
    public static final Item CANNED_FOOD = new ItemFoodBase("canned_food", Rarity.COMMON, 6, 0.6F);
    public static final Item SCRAP_METAL = new ItemBase("scrap_metal", Rarity.COMMON);
    // --- Необычные ---
    public static final Item MEDKIT = new ItemBase("medkit", Rarity.UNCOMMON);
    public static final Item GAS_MASK_FILTER = new ItemBase("gas_mask_filter", Rarity.UNCOMMON);
    // --- Редкие ---
    public static final Item MICROCHIP = new ItemBase("microchip", Rarity.RARE);
    // --- Эпические ---
    public static final Item CLASSIFIED_DOCUMENTS = new ItemBase("classified_documents", Rarity.EPIC);

    private static final Item[] ALL = {
            BANDAGE, CANNED_FOOD, SCRAP_METAL, MEDKIT, GAS_MASK_FILTER, MICROCHIP, CLASSIFIED_DOCUMENTS
    };

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(ALL);
    }

    /** Нужно клиенту для регистрации моделей. */
    public static Item[] getAll() {
        return ALL.clone();
    }

    private ModItems() {
    }
}
