package ru.despitechernobyl.mc.init;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.block.BlockLootContainer;
import ru.despitechernobyl.core.ContainerType;

/** Все блоки мода и их предметы-блоки. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID)
public final class ModBlocks {

    public static final Block WOODEN_CRATE = new BlockLootContainer(ContainerType.WOODEN_CRATE);
    public static final Block METAL_LOCKER = new BlockLootContainer(ContainerType.METAL_LOCKER);
    public static final Block MILITARY_CRATE = new BlockLootContainer(ContainerType.MILITARY_CRATE);

    private static final Block[] ALL = {WOODEN_CRATE, METAL_LOCKER, MILITARY_CRATE};

    private static final Item[] ITEM_BLOCKS = new Item[ALL.length];

    static {
        for (int i = 0; i < ALL.length; i++) {
            ITEM_BLOCKS[i] = new ItemBlock(ALL[i]).setRegistryName(ALL[i].getRegistryName());
        }
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(ALL);
    }

    @SubscribeEvent
    public static void registerItemBlocks(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(ITEM_BLOCKS);
    }

    /** Нужно клиенту для регистрации моделей. */
    public static Item[] getItemBlocks() {
        return ITEM_BLOCKS.clone();
    }

    private ModBlocks() {
    }
}
