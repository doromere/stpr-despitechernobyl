package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionPhase;

/**
 * Небо выброса: насколько оно «включено» сейчас (0..1). Растёт, пока идёт предупреждение 2 и волна, и спадает после выброса, поэтому небо
 * плавно темнеет и плавно возвращается (за 3 секунды). Само небо рисует {@code mc/client/sky/SkySphere}, оно спрашивает это число.
 * Какое именно небо показывать, задаёт настройка {@code sky.emissionName} (по умолчанию `emission`, пока это заглушка из tools/gen_emission_sky.py).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionSky {

    private static final double FADE_SECONDS = 3.0;

    private static double factor;
    private static long lastNanos = -1L;

    private EmissionSky() {
    }

    /** Насколько включено небо выброса: 0 нет, 1 полностью. */
    public static double factor() {
        return factor;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        Minecraft mc = Minecraft.getMinecraft();
        EmissionPhase phase = mc.world == null ? EmissionPhase.CALM : ClientEmissionState.getPhase();
        boolean want = phase == EmissionPhase.WARNING_2 || phase == EmissionPhase.WAVE;
        if (mc.isGamePaused()) {
            return;
        }
        double step = dt / FADE_SECONDS;
        factor = want ? Math.min(1.0, factor + step) : Math.max(0.0, factor - step);
    }
}
