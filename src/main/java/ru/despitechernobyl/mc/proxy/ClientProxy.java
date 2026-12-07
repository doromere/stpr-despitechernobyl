package ru.despitechernobyl.mc.proxy;

import net.minecraftforge.client.model.obj.OBJLoader;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import net.minecraftforge.client.ClientCommandHandler;
import ru.despitechernobyl.mc.client.camera.CameraHandler;
import ru.despitechernobyl.mc.client.inventory.InventoryScreenHandler;
import ru.despitechernobyl.mc.client.pda.CommandPda;
import ru.despitechernobyl.mc.client.sky.CommandSky;
import ru.despitechernobyl.mc.client.pda.PdaHandler;

/** Код только для клиента (модели, интерфейсы, рендер, клавиши). Сюда позже придут оружие и HUD. */
@SideOnly(Side.CLIENT)
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        ru.despitechernobyl.mc.client.branding.WindowBranding.apply();
        // Включаем загрузчик .obj для наших моделей (assets/despitechernobyl/models/block/*.obj).
        OBJLoader.INSTANCE.addDomain(Reference.MOD_ID);
        // предметы на земле: у артефактов с 3D-моделью рисуется модель, у остальных всё как раньше (mc/client/artifact)
        net.minecraftforge.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(net.minecraft.entity.item.EntityItem.class,
                manager -> new ru.despitechernobyl.mc.client.artifact.RenderArtifactItem(manager, net.minecraft.client.Minecraft.getMinecraft().getRenderItem()));
        ((net.minecraft.client.resources.IReloadableResourceManager) net.minecraft.client.Minecraft.getMinecraft().getResourceManager())
                .registerReloadListener(resourceManager -> ru.despitechernobyl.mc.client.artifact.ArtifactModels.clear());
        net.minecraftforge.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(ru.despitechernobyl.mc.anomaly.EntityBolt.class,
                manager -> new net.minecraft.client.renderer.entity.RenderSnowball<ru.despitechernobyl.mc.anomaly.EntityBolt>(manager,
                        ru.despitechernobyl.mc.init.ModItems.BOLT, net.minecraft.client.Minecraft.getMinecraft().getRenderItem()));
    }

    @Override
    public void openZoneGui(net.minecraft.util.math.BlockPos pos) {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(new ru.despitechernobyl.mc.client.radiation.GuiRadiationZone(pos));
    }

    @Override
    public void openWorkbenchGui(net.minecraft.util.math.BlockPos station) {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(new ru.despitechernobyl.mc.client.crafting.GuiWorkbench(station));
    }

    @Override
    public void openEditorGui(net.minecraft.util.math.BlockPos pos) {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(new ru.despitechernobyl.mc.client.editor.GuiModelEditor(pos));
    }

    @Override
    public String language() {
        return net.minecraft.client.Minecraft.getMinecraft().gameSettings.language;
    }

    @Override
    public void init(FMLInitializationEvent event) {
        super.init(event);
        ru.despitechernobyl.mc.client.branding.WindowBranding.apply();
        ru.despitechernobyl.mc.client.branding.DiscordPresence.start();
        // Клавиши регистрируются при загрузке мода, до чтения настроек управления игрока.
        CameraHandler.registerKeys();
        PdaHandler.init();
        ru.despitechernobyl.mc.client.crafting.CraftKey.init();
        ru.despitechernobyl.mc.client.hud.HudVisibility.init();
        ru.despitechernobyl.mc.client.anomaly.BoltKey.init();
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(ru.despitechernobyl.mc.tile.TileEntityLootContainer.class,
                new ru.despitechernobyl.mc.client.editor.TesrLootContainer());
        InventoryScreenHandler.init();
        ru.despitechernobyl.mc.client.quickuse.QuickUseKey.init();
        ru.despitechernobyl.mc.client.hud.QuickSlotsHud.init();
        ru.despitechernobyl.mc.client.weapon.WeaponHandler.init();
        ClientCommandHandler.instance.registerCommand(new CommandPda());
        ClientCommandHandler.instance.registerCommand(new CommandSky());
        ClientCommandHandler.instance.registerCommand(new ru.despitechernobyl.mc.client.weapon.CommandWeapon());
        ClientCommandHandler.instance.registerCommand(new ru.despitechernobyl.mc.client.itemanim.CommandItemAnim());
        ClientCommandHandler.instance.registerCommand(new ru.despitechernobyl.mc.client.hud.CommandHud());
    }
}
