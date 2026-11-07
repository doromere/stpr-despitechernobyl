package ru.despitechernobyl.mc.client.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.client.ui.UiFont;

/** Полоска применения предмета внизу экрана (временная, пока нет анимации): название и сколько осталось. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ItemUseHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final int BAR_W = 360;
    private static final int BAR_H = 14;
    private static final int BAR_Y = 800;

    private ItemUseHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL || !ClientItemUse.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (HudVisibility.isHidden() || mc.currentScreen != null) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        int sf = sr.getScaleFactor();
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sf;
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        double p = ClientItemUse.progress();
        String name = ClientItemUse.getItemId();
        Item item = name == null ? null : Item.REGISTRY.getObject(new ResourceLocation(name));
        String title = item == null ? "" : item.getItemStackDisplayName(new ItemStack(item));

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        int x = (int) ((CANVAS_W - BAR_W) / 2.0);
        Gui.drawRect(x - 2, BAR_Y - 2, x + BAR_W + 2, BAR_Y + BAR_H + 2, 0xEB2B2B2B);
        Gui.drawRect(x, BAR_Y, x + BAR_W, BAR_Y + BAR_H, 0xFF363636);
        Gui.drawRect(x, BAR_Y, x + (int) Math.round(BAR_W * p), BAR_Y + BAR_H, 0xFFA0A0A0);
        UiFont.regular().drawCentered(title, (float) (CANVAS_W / 2.0), BAR_Y - 34, 26, 0xFFEDEDED, 0f);
        GlStateManager.popMatrix();
    }
}
