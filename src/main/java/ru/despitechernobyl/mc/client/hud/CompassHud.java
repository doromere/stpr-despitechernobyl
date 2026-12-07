package ru.despitechernobyl.mc.client.hud;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.ui.CompassMath;
import ru.despitechernobyl.core.ui.HudLayout;
import ru.despitechernobyl.mc.client.ui.UiDraw;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Верхний компас HUD v3 по макету автора (art/ui/new_compass.png + new_VIEW.png, 1920x1080):
 * - Азимут сверху по центру (015°), маленький указатель-треугольник,
 * - Тонкая горизонтальная линия с плавным затуханием к краям (ширина 512 px),
 * - Деления каждые 5°, числа каждые 15° и стороны света (С, СВ, В, ЮВ, Ю, ЮЗ, З, СЗ).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class CompassHud {

    private static final double TOP_Y = 22.0;
    private static final double BAR_HALF_W = 256.0; // полная ширина 512 px
    private static final double HALF_FOV_DEG = 75.0; // видимый сектор 150° на всю полосу

    private CompassHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGameOverlayEvent.Post event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || player.isSpectator() || !ModConfig.ui.showCompass || HudVisibility.isHidden()) {
            return;
        }
        // Плавно интерполируем yaw внутри кадра для шёлкового движения компаса
        float yaw = player.prevRotationYaw + (player.rotationYaw - player.prevRotationYaw) * event.getPartialTicks();
        double azimuth = CompassMath.yawToAzimuth(yaw);
        boolean ru = mc.gameSettings.language == null
                || mc.gameSettings.language.toLowerCase(Locale.ROOT).startsWith("ru");

        HudLayout.Frame hud = HudScreen.begin(mc);
        GlStateManager.translate((float) hud.centerX(), (float) hud.topY(TOP_Y), 0.0F);

        UiFont bold = UiFont.bold();
        UiFont regular = UiFont.regular();

        // 1. Азимут по центру сверху (015°) с контрастной тенью
        String azText = CompassMath.formatAzimuth(azimuth);
        bold.drawCentered(azText, 0.8F, 1.0F, 12.0F, 0xCC000000, 0.4F);
        bold.drawCentered(azText, 0.0F, 0.0F, 12.0F, 0xFFFFFFFF, 0.4F);

        // 2. Белый треугольник-указатель вниз (y=16..20) с тёмной тенью
        UiDraw.polygon(0xAA000000, -4.2F, 15.8F, 4.2F, 15.8F, 0.0F, 20.6F);
        UiDraw.polygon(0xFFFFFFFF, -3.5F, 15.5F, 3.5F, 15.5F, 0.0F, 19.6F);

        // 3. Контрастная горизонтальная линия с плавным fade-out по краям (y=22)
        drawFadingLine((float) -BAR_HALF_W, (float) BAR_HALF_W, 22.0F);

        // 4. Деления каждые 5° и подписи каждые 15°
        int startDeg = (int) Math.floor((azimuth - HALF_FOV_DEG) / 5.0) * 5;
        int endDeg = (int) Math.ceil((azimuth + HALF_FOV_DEG) / 5.0) * 5;
        for (int deg = startDeg; deg <= endDeg; deg += 5) {
            double delta = CompassMath.angleDelta(deg, azimuth);
            double norm = delta / HALF_FOV_DEG;
            double fade = CompassMath.edgeFade(norm);
            if (fade <= 0.02) {
                continue;
            }
            float x = (float) (norm * BAR_HALF_W);
            int dNorm = ((deg % 360) + 360) % 360;
            boolean mainCard = CompassMath.isMainCardinal(dNorm);
            String card = CompassMath.cardinalLabel(dNorm, ru);
            boolean major = (dNorm % 15 == 0);

            int tickH = mainCard ? 11 : (major ? 7 : 4);
            int tickCol = HudV3Draw.withAlpha(mainCard ? 0xFFFFFFFF : (major ? 0xFFD2D2D2 : 0xFF9A9A9A), fade);
            int tickShadow = HudV3Draw.withAlpha(0xAA000000, fade);
            int xi = Math.round(x);
            if (mainCard) {
                Gui.drawRect(xi - 1, 22, xi + 2, 23 + tickH, tickShadow);
                Gui.drawRect(xi - 1, 22, xi + 1, 22 + tickH, tickCol);
            } else {
                Gui.drawRect(xi + 1, 22, xi + 2, 23 + tickH, tickShadow);
                Gui.drawRect(xi, 22, xi + 1, 22 + tickH, tickCol);
            }

            if (major) {
                String label = card != null ? card : String.valueOf(dNorm);
                float fontSize = mainCard ? 12.5F : (card != null ? 11.0F : 10.0F);
                UiFont font = mainCard ? bold : regular;
                int textCol = HudV3Draw.withAlpha(mainCard ? 0xFFFFFFFF : (card != null ? 0xFFE6E6E6 : 0xFFC4C4C4), fade);
                int shCol = HudV3Draw.withAlpha(0xCC000000, fade);
                font.drawCentered(label, x + 0.8F, 38.5F, fontSize, shCol, 0.2F);
                font.drawCentered(label, x, 37.5F, fontSize, textCol, 0.2F);
            }
        }

        HudScreen.end();
    }

    /** Тонкая горизонтальная линия компаса: в центре чёткая светлая, к краям сходит в 0. */
    private static void drawFadingLine(float x0, float x1, float y) {
        float midL = x0 + (x1 - x0) * 0.22F;
        float midR = x1 - (x1 - x0) * 0.22F;
        GlStateManager.disableTexture2D();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // левый fade-in
        buf.pos(x0, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.0F).endVertex();
        buf.pos(midL, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(midL, y, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(x0, y, 0).color(0.92F, 0.92F, 0.92F, 0.0F).endVertex();
        // центр
        buf.pos(midL, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(midR, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(midR, y, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(midL, y, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        // правый fade-out
        buf.pos(midR, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        buf.pos(x1, y + 1.0F, 0).color(0.92F, 0.92F, 0.92F, 0.0F).endVertex();
        buf.pos(x1, y, 0).color(0.92F, 0.92F, 0.92F, 0.0F).endVertex();
        buf.pos(midR, y, 0).color(0.92F, 0.92F, 0.92F, 0.78F).endVertex();
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableTexture2D();
    }
}
