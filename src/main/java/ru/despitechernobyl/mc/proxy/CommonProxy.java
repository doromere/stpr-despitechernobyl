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
        ru.despitechernobyl.mc.artifact.ModArtifactCatalog.install();
        ru.despitechernobyl.mc.npc.ModTraderCatalog.install();
        ru.despitechernobyl.mc.quest.ModQuestCatalog.install();
        GameRegistry.registerTileEntity(TileEntityLootContainer.class,
                new ResourceLocation(Reference.MOD_ID, "loot_container"));
        PlayerInventoryHolder.register();
        ru.despitechernobyl.mc.stash.PlayerStashHolder.register();
        ru.despitechernobyl.mc.quest.PlayerQuestHolder.register();
        ru.despitechernobyl.mc.economy.PlayerBalance.register();
        PlayerRadiation.register();
        ru.despitechernobyl.mc.toxic.PlayerToxic.register();
        ru.despitechernobyl.mc.psi.PlayerPsi.register();
        ru.despitechernobyl.mc.thermal.PlayerThermal.register();
        ru.despitechernobyl.mc.bleeding.PlayerBleeding.register();
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.radiation.TileEntityRadiationZone.class,
                new ResourceLocation(Reference.MOD_ID, "radiation_zone"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityAnomaly.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_springboard"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityVortex.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_vortex"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityElectra.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_electra"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityFry.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_fry"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityWhirl.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_whirl"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityKissel.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_kissel"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityFuzz.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_fuzz"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityPlasma.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_plasma"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityPsiWall.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_psi_wall"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntitySpaceBubble.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_bubble"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityBubbleExit.class,
                new ResourceLocation(Reference.MOD_ID, "bubble_exit"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntityPendulum.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_pendulum"));
        GameRegistry.registerTileEntity(ru.despitechernobyl.mc.anomaly.TileEntitySteam.class,
                new ResourceLocation(Reference.MOD_ID, "anomaly_steam"));
        net.minecraftforge.fml.common.registry.EntityRegistry.registerModEntity(new ResourceLocation(Reference.MOD_ID, "bolt"),
                ru.despitechernobyl.mc.anomaly.EntityBolt.class, "bolt", 0, ru.despitechernobyl.DespiteChernobyl.instance, 64, 10, true);
        ru.despitechernobyl.mc.crafting.PlayerRecipes.register();
        ru.despitechernobyl.mc.crafting.ModUpgradeRules.load();
        ModNetwork.register();
    }

    /** Открыть окно настройки маркера зоны (только клиент). */
    public void openZoneGui(net.minecraft.util.math.BlockPos pos) {
    }

    /** Открыть окно верстака (только клиент): {@code station} это блок верстака, null для крафта без верстака. */
    public void openWorkbenchGui(net.minecraft.util.math.BlockPos station) {
    }

    /** Открыть редактор объекта (только клиент). */
    public void openEditorGui(net.minecraft.util.math.BlockPos pos) {
    }

    /** Язык игрока для названий из items.json: на сервере английский, на клиенте язык из настроек игры. */
    public String language() {
        return "en_us";
    }

    public void init(FMLInitializationEvent event) {
    }

    public void postInit(FMLPostInitializationEvent event) {
        ru.despitechernobyl.mc.npc.CustomNpcGuard.hideRemovedItems();
    }
}
