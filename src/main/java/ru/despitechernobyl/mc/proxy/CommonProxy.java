package ru.despitechernobyl.mc.proxy;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.inventory.PlayerInventoryHolder;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.radiation.PlayerRadiation;
import ru.despitechernobyl.mc.tile.TileEntityLootContainer;

/** Код, который выполняется и на клиенте, и на сервере. */
public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        GameRegistry.registerTileEntity(TileEntityLootContainer.class,
                new ResourceLocation(Reference.MOD_ID, "loot_container"));
        PlayerInventoryHolder.register();
        PlayerRadiation.register();
        ModNetwork.register();
    }

    public void init(FMLInitializationEvent event) {
    }

    public void postInit(FMLPostInitializationEvent event) {
    }
}
