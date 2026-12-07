package ru.despitechernobyl.mc.client.item;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.client.hud.HudScreen;
import ru.despitechernobyl.mc.client.hud.HudVisibility;
import ru.despitechernobyl.mc.client.ui.UiFont;

/** Полоска применения предмета внизу экрана (временная, пока нет анимации): название и сколько осталось. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ItemUseHud {

    private static final int BAR_W = 360;
    private static final int BAR_H = 14;
    private static final double BAR_Y_RATIO = 0.74;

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
        double p = ClientItemUse.progress();
        String name = ClientItemUse.getItemId();
        Item item = name == null ? null : Item.REGISTRY.getObject(new ResourceLocation(name));
        String title = item == null ? "" : item.getItemStackDisplayName(new ItemStack(item));

        HudLayout.Frame hud = HudScreen.begin(mc);
        int x = (int) Math.round(hud.centerX() - BAR_W * 0.5);
        int barY = (int) Math.round(hud.height * BAR_Y_RATIO);
        Gui.drawRect(x - 2, barY - 2, x + BAR_W + 2, barY + BAR_H + 2, 0xEB2B2B2B);
        Gui.drawRect(x, barY, x + BAR_W, barY + BAR_H, 0xFF363636);
        Gui.drawRect(x, barY, x + (int) Math.round(BAR_W * p), barY + BAR_H, 0xFFA0A0A0);
        UiFont.regular().drawCentered(title, (float) hud.centerX(), barY - 34, 26, 0xFFEDEDED, 0f);
        HudScreen.end();
    }
}
