package ru.despitechernobyl.mc.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Тонкий адаптер Minecraft/OpenGL над чистым расчётом разметки {@link HudLayout}.
 * Все виджеты HUD v3 вызывают {@link #begin(Minecraft)} и {@link #end()} вместо ручного
 * пересчёта {@code ScaledResolution} и фиксированного холста 1920×1080 с полями.
 */
public final class HudScreen {

    private HudScreen() {
    }

    public static HudLayout.Frame current(Minecraft mc) {
        ScaledResolution sr = new ScaledResolution(mc);
        return HudLayout.compute(
                mc.displayWidth,
                mc.displayHeight,
                sr.getScaleFactor(),
                ModConfig.ui.hudScale,
                ModConfig.ui.autoScaleHud);
    }

    public static HudLayout.Frame begin(Minecraft mc) {
        HudLayout.Frame frame = current(mc);
        GlStateManager.pushMatrix();
        GlStateManager.scale((float) frame.guiScale, (float) frame.guiScale, 1.0F);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        return frame;
    }

    public static void end() {
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }
}
