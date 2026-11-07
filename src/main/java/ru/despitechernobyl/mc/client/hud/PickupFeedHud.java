package ru.despitechernobyl.mc.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.PickupFeed;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Лента подбора справа над панелью здоровья: «+ Бинт ×2», красным «Нет места». Строки гаснут через три секунды.
 * Список строк это {@link PickupFeed} (ядро); здесь только приём событий от сервера и рисование на холсте 1920×1080.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PickupFeedHud {

    private static final double CANVAS_W = 1920.0;
    private static final double CANVAS_H = 1080.0;
    private static final PickupFeed FEED = new PickupFeed(3.2, 0.7, 5);
    private static long lastNanos = -1L;

    private PickupFeedHud() {
    }

    public static void pickup(String itemId, int count) {
        if (!ModConfig.ui.showPickupFeed) {
            return;
        }
        FEED.addPickup(itemId, nameOf(itemId), count);
    }

    public static void noSpace() {
        if (!ModConfig.ui.showPickupFeed) {
            return;
        }
        FEED.addWarning("no_space", I18n.format("ui.despitechernobyl.feed.no_space"));
    }

    private static String nameOf(String itemId) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(itemId));
        return item == null ? itemId : new ItemStack(item).getDisplayName();
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (!mc.isGamePaused()) {
            FEED.update(dt);
        }
        if (FEED.entries().isEmpty() || HudVisibility.isHidden() || mc.player == null) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        double cs = Math.min(mc.displayWidth / CANVAS_W, mc.displayHeight / CANVAS_H) / sr.getScaleFactor();
        double offX = (sr.getScaledWidth_double() - CANVAS_W * cs) / 2.0;
        double offY = (sr.getScaledHeight_double() - CANVAS_H * cs) / 2.0;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) offX, (float) offY, 0.0F);
        GlStateManager.scale((float) cs, (float) cs, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        // над панелью здоровья (справа внизу): нижняя строка на 40 точек выше её верхнего края
        double bottom = CANVAS_H - 24 - 232 * ModConfig.ui.statusHudScale - 40;
        int lineH = 38;
        java.util.List<PickupFeed.Entry> list = FEED.entries();
        UiFont font = UiFont.regular();
        for (int i = list.size() - 1, row = 0; i >= 0; i--, row++) {
            PickupFeed.Entry e = list.get(i);
            double a = FEED.alpha(e);
            int alpha = (int) Math.max(1, Math.round(a * 255.0));
            String text = e.isWarning() ? e.getLabel() : "+ " + e.getLabel() + (e.getCount() > 1 ? "  \u00D7" + e.getCount() : "");
            float size = 20;
            float width = font.width(text, size, 0.0F);
            double right = CANVAS_W - 40;
            double y = bottom - row * lineH;
            int back = ((int) Math.round(a * 0xB0) << 24) | 0x1A1A1A;
            net.minecraft.client.gui.Gui.drawRect((int) (right - width - 28), (int) (y - 8), (int) right, (int) (y + 28), back);
            int accent = e.isWarning() ? 0xD2503F : 0x9A9A9A;
            net.minecraft.client.gui.Gui.drawRect((int) (right - width - 28), (int) (y - 8), (int) (right - width - 25), (int) (y + 28), (alpha << 24) | accent);
            int color = (alpha << 24) | (e.isWarning() ? 0xE8604C : 0xEDEDED);
            font.draw(text, (float) (right - width - 14), (float) y, size, color, 0.0F);
        }
        GlStateManager.popMatrix();
    }
}
