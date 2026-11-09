package ru.despitechernobyl.mc.init;

import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.artifact.ModArtifactCatalog;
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
    public static final Item ANTI_RAD = new ItemBase("anti_rad", Rarity.UNCOMMON);
    public static final Item GAS_MASK_FILTER = new ItemBase("gas_mask_filter", Rarity.UNCOMMON);
    // --- Редкие ---
    public static final Item MICROCHIP = new ItemBase("microchip", Rarity.RARE);
    // --- Эпические ---
    public static final Item CLASSIFIED_DOCUMENTS = new ItemBase("classified_documents", Rarity.EPIC);

    // --- Экипировка (пока заглушки для проверки инвентаря; свойства в items.json) ---
    public static final Item SUIT_STALKER = new ItemBase("suit_stalker", Rarity.UNCOMMON);
    public static final Item SUIT_HAZMAT = new ItemBase("suit_hazmat", Rarity.EPIC);
    public static final Item BACKPACK_SMALL = new ItemBase("backpack_small", Rarity.COMMON);
    public static final Item BACKPACK_LARGE = new ItemBase("backpack_large", Rarity.RARE);
    public static final Item ARTIFACT_CONTAINER = new ItemBase("artifact_container", Rarity.RARE);
    public static final Item NVG_PN14 = new ItemBase("nvg_pn14", Rarity.UNCOMMON);
    public static final Item DETECTOR_ECHO = new ItemBase("detector_echo", Rarity.UNCOMMON);
    public static final Item MODULE_RAD_PLATE = new ItemBase("module_rad_plate", Rarity.RARE);
    public static final Item MODULE_TITANIUM_MESH = new ItemBase("module_titanium_mesh", Rarity.RARE);

    // --- Ваши предметы: сюда скрипт tools/new_item.py добавляет новые строки (строки-маркеры в квадратных скобках не удалять) ---
    public static final Item BALLON = new ItemBase("ballon", Rarity.UNCOMMON);
    public static final Item NESTAB_ANOM_PRIBOR = new ItemBase("nestab_anom_pribor", Rarity.UNCOMMON);
    public static final Item ANTIDOTE = new ItemBase("antidote", Rarity.UNCOMMON);
    public static final Item PSI_BLOCKER = new ItemBase("psi_blocker", Rarity.RARE);
    /** Инструмент операторов и строителей: размер и поворот моделей (ящиков) в мире. */
    public static final Item MODEL_EDITOR = new ru.despitechernobyl.mc.item.ItemModelEditor();
    /** Инструмент строителей: связывает пространственный пузырь с точкой выхода. */
    public static final Item BUBBLE_LINKER = new ru.despitechernobyl.mc.item.ItemBubbleLinker();
    public static final Item CLOTH = new ItemBase("cloth", Rarity.COMMON);
    public static final Item REAGENT = new ItemBase("reagent", Rarity.UNCOMMON);
    public static final Item ELECTRONICS = new ItemBase("electronics", Rarity.UNCOMMON);
    public static final Item BLUEPRINT_MEDKIT = new ItemBase("blueprint_medkit", Rarity.RARE);
    public static final Item BLUEPRINT_ANTIDOTE = new ItemBase("blueprint_antidote", Rarity.RARE);
    public static final Item BLUEPRINT_PSI_BLOCKER = new ItemBase("blueprint_psi_blocker", Rarity.EPIC);
    public static final Item BLUEPRINT_MICROCHIP = new ItemBase("blueprint_microchip", Rarity.EPIC);
    public static final Item REPAIR_KIT_ARMOR_LIGHT = new ItemBase("repair_kit_armor_light", Rarity.UNCOMMON);
    public static final Item REPAIR_KIT_ARMOR_MEDIUM = new ItemBase("repair_kit_armor_medium", Rarity.UNCOMMON);
    public static final Item REPAIR_KIT_ARMOR_HEAVY = new ItemBase("repair_kit_armor_heavy", Rarity.RARE);
    public static final Item REPAIR_KIT_PISTOL = new ItemBase("repair_kit_pistol", Rarity.UNCOMMON);
    public static final Item REPAIR_KIT_SMG = new ItemBase("repair_kit_smg", Rarity.UNCOMMON);
    public static final Item REPAIR_KIT_MG = new ItemBase("repair_kit_mg", Rarity.RARE);
    public static final Item REPAIR_KIT_RIFLE = new ItemBase("repair_kit_rifle", Rarity.RARE);
    public static final Item TARPAULIN_SHEET = new ItemBase("tarpaulin_sheet", Rarity.COMMON);
    public static final Item REINFORCED_FABRIC = new ItemBase("reinforced_fabric", Rarity.UNCOMMON);
    public static final Item SYNTHETIC_FABRIC = new ItemBase("synthetic_fabric", Rarity.UNCOMMON);
    public static final Item TEXTILE_GLUE = new ItemBase("textile_glue", Rarity.COMMON);
    public static final Item POLYURETHANE_GLUE = new ItemBase("polyurethane_glue", Rarity.UNCOMMON);
    public static final Item DISMACOL_GLUE = new ItemBase("dismacol_glue", Rarity.RARE);
    public static final Item SEWING_KIT = new ItemBase("sewing_kit", Rarity.COMMON);
    public static final Item DEGREASER = new ItemBase("degreaser", Rarity.COMMON);
    public static final Item GUN_OIL = new ItemBase("gun_oil", Rarity.COMMON);
    public static final Item GREASE = new ItemBase("grease", Rarity.UNCOMMON);
    public static final Item CLEANING_TIPS = new ItemBase("cleaning_tips", Rarity.UNCOMMON);
    public static final Item CLEANING_ROD = new ItemBase("cleaning_rod", Rarity.UNCOMMON);
    public static final Item UPGRADE_KIT_ARMOR_LIGHT = new ItemBase("upgrade_kit_armor_light", Rarity.UNCOMMON);
    public static final Item UPGRADE_KIT_ARMOR_MEDIUM = new ItemBase("upgrade_kit_armor_medium", Rarity.UNCOMMON);
    public static final Item UPGRADE_KIT_ARMOR_HEAVY = new ItemBase("upgrade_kit_armor_heavy", Rarity.RARE);
    public static final Item MOD_CERAMIC_PANELS = new ItemBase("mod_ceramic_panels", Rarity.RARE);
    public static final Item MOD_IMPREGNATION_1 = new ItemBase("mod_impregnation_1", Rarity.UNCOMMON);
    public static final Item MOD_IMPREGNATION_2 = new ItemBase("mod_impregnation_2", Rarity.RARE);
    public static final Item MOD_THERMAL_INSERTS = new ItemBase("mod_thermal_inserts", Rarity.RARE);
    public static final Item MOD_PSI_SHIELD = new ItemBase("mod_psi_shield", Rarity.RARE);
    public static final Item MOD_POLYMER_PLATING = new ItemBase("mod_polymer_plating", Rarity.UNCOMMON);
    public static final Item MOD_CLOTTING_SYSTEM = new ItemBase("mod_clotting_system", Rarity.RARE);
    public static final Item BOLT = new ItemBase("bolt", Rarity.COMMON);
    public static final Item COOLING_GEL = new ItemBase("cooling_gel", Rarity.UNCOMMON);
    // --- Артефакты: редкость считается из свойств в artifacts.json (core/artifact/ArtifactRarity); в мире не склеиваются в стопки ---
    public static final Item PORCUPINE = artifact("porcupine");
    public static final Item SLUG = artifact("slug");
    public static final Item EMBER = artifact("ember");
    public static final Item SPARK = artifact("spark");
    public static final Item SPRING = artifact("spring");
    public static final Item ZONE_HEART = artifact("zone_heart");
    public static final Item PUSTYSHKA = artifact("pustyshka");
    public static final Item BATTERY = new ItemBase("battery", Rarity.COMMON);
    public static final Item BANKA_KANIFOL = new ItemBase("banka_kanifol", Rarity.COMMON);
    public static final Item TECT_OSNOV = new ItemBase("tect_osnov", Rarity.COMMON);
    public static final Item STAL_PRAZ = new ItemBase("stal_praz", Rarity.COMMON);
    public static final Item BLACK_BOX = new ItemBase("black_box", Rarity.EPIC);
    public static final Item MOBILE_WORK = new ItemBase("mobile_work", Rarity.EPIC);
    public static final Item NOTEBOOK_PRISE = new ItemBase("notebook_prise", Rarity.RARE);
    public static final Item VEREVKA = new ItemBase("verevka", Rarity.UNCOMMON);
    public static final Item MOTOK_MEDNOY = new ItemBase("motok_mednoy", Rarity.UNCOMMON);
    public static final Item HK416 = new ItemBase("hk416", Rarity.RARE);
    // [new_item.py:fields]

    /** Артефакт: редкость из свойств в artifacts.json (запасная: обычный), в мире не склеивается в стопки (каждый лежит отдельно). */
    private static Item artifact(String name) {
        return new ItemBase(name, ModArtifactCatalog.rarityOf(name, Rarity.COMMON)).setMaxStackSize(1);
    }

    private static final Item[] ALL = {
            BANDAGE, CANNED_FOOD, SCRAP_METAL, MEDKIT, ANTI_RAD, GAS_MASK_FILTER, MICROCHIP, CLASSIFIED_DOCUMENTS,
            SUIT_STALKER, SUIT_HAZMAT, BACKPACK_SMALL, BACKPACK_LARGE, ARTIFACT_CONTAINER, NVG_PN14, DETECTOR_ECHO,
            MODULE_RAD_PLATE, MODULE_TITANIUM_MESH,
            BALLON,
            NESTAB_ANOM_PRIBOR,
            ANTIDOTE,
            PSI_BLOCKER,
            MODEL_EDITOR,
            BUBBLE_LINKER,
            CLOTH,
            REAGENT,
            ELECTRONICS,
            BLUEPRINT_MEDKIT,
            BLUEPRINT_ANTIDOTE,
            BLUEPRINT_PSI_BLOCKER,
            BLUEPRINT_MICROCHIP,
            REPAIR_KIT_ARMOR_LIGHT,
            REPAIR_KIT_ARMOR_MEDIUM,
            REPAIR_KIT_ARMOR_HEAVY,
            REPAIR_KIT_PISTOL,
            REPAIR_KIT_SMG,
            REPAIR_KIT_MG,
            REPAIR_KIT_RIFLE,
            TARPAULIN_SHEET,
            REINFORCED_FABRIC,
            SYNTHETIC_FABRIC,
            TEXTILE_GLUE,
            POLYURETHANE_GLUE,
            DISMACOL_GLUE,
            SEWING_KIT,
            DEGREASER,
            GUN_OIL,
            GREASE,
            CLEANING_TIPS,
            CLEANING_ROD,
            UPGRADE_KIT_ARMOR_LIGHT,
            UPGRADE_KIT_ARMOR_MEDIUM,
            UPGRADE_KIT_ARMOR_HEAVY,
            MOD_CERAMIC_PANELS,
            MOD_IMPREGNATION_1,
            MOD_IMPREGNATION_2,
            MOD_THERMAL_INSERTS,
            MOD_PSI_SHIELD,
            MOD_POLYMER_PLATING,
            MOD_CLOTTING_SYSTEM,
            BOLT,
            COOLING_GEL,
            PORCUPINE,
            SLUG,
            EMBER,
            SPARK,
            SPRING,
            ZONE_HEART,
            PUSTYSHKA,
            BATTERY,
            BANKA_KANIFOL,
            TECT_OSNOV,
            STAL_PRAZ,
            BLACK_BOX,
            MOBILE_WORK,
            NOTEBOOK_PRISE,
            VEREVKA,
            MOTOK_MEDNOY,
            HK416,
            // [new_item.py:all]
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
