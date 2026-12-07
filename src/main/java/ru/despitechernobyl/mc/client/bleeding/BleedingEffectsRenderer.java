package ru.despitechernobyl.mc.client.bleeding;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.bleeding.BleedingState;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Экранный эффект кровотечения: лёгкая красная пульсирующая виньетка через GLSL-шейдер
 * (рисуется в RenderGameOverlayEvent.Pre, под элементами HUD). Без звука сердцебиения.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class BleedingEffectsRenderer {

    private static final double SMOOTH_SECONDS = 0.45;
    private static double shownLevel = 0.0;
    private static double phase = 0.0;
    private static double clock = 0.0;
    private static long lastNanos = -1L;

    private BleedingEffectsRenderer() {
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        if (mc.isGamePaused()) {
            dt = 0.0;
        }
        if (player == null || mc.world == null || !ModConfig.ui.bleedingEffects || player.getHealth() <= 0.0F) {
            shownLevel = 0.0;
            return;
        }
        double target = ClientBleedingState.getLevel();
        shownLevel += (target - shownLevel) * (1.0 - Math.exp(-dt / SMOOTH_SECONDS));
        if (shownLevel < 0.05 && target <= 0.05) {
            shownLevel = 0.0;
        }
        if (shownLevel > 0.05) {
            float freq = BleedingState.pulseFrequencyHz(shownLevel);
            phase += dt * freq * Math.PI * 2.0;
            clock += dt;
        }
    }

    @SubscribeEvent
    public static void onOverlay(RenderGameOverlayEvent.Pre event) {
        if (event.getType() != RenderGameOverlayEvent.ElementType.ALL || shownLevel <= 0.5) {
            return;
        }
        float intensity = BleedingState.vignetteIntensity(shownLevel);
        if (intensity <= 0.002F) {
            return;
        }
        // Мягкая синусоидальная пульсация 0..1 (без резких скачков)
        float pulse = (float) (0.5 + 0.5 * Math.sin(phase));
        ScaledResolution sr = new ScaledResolution(Minecraft.getMinecraft());
        BleedingVignetteShader.draw(sr.getScaledWidth(), sr.getScaledHeight(), intensity, pulse, (float) clock);
    }
}
