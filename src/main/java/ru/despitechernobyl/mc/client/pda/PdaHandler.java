package ru.despitechernobyl.mc.client.pda;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaPlayback;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Достать ПДА по клавише P (по умолчанию), повторное нажатие убирает его.
 * Пока ПДА в руках, вместо ванильной руки рисуется наша сцена (PdaRenderer).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PdaHandler {

    public static final KeyBinding TOGGLE = new KeyBinding(
            "key.despitechernobyl.pda_toggle", KeyConflictContext.IN_GAME, Keyboard.KEY_P,
            "key.categories.despitechernobyl");

    private static PdaModel model;
    private static PdaPlayback playback;
    private static long lastNanos = -1L;

    /** Кадр, зафиксированный командой /dcpda frame N для подгонки положения; NaN = не зафиксирован. */
    private static double debugFrame = Double.NaN;

    /** Вызывается при запуске клиента (ClientProxy.init): регистрирует клавишу и сразу проверяет файл модели. */
    public static void init() {
        ClientRegistry.registerKeyBinding(TOGGLE);
        model = PdaModelLoader.load();
        if (model != null) {
            playback = new PdaPlayback(model.fps, model.holdFrame);
        }
    }

    public static PdaModel getModel() {
        return model;
    }

    public static PdaPlayback getPlayback() {
        return playback;
    }

    public static void setDebugFrame(double frame) {
        debugFrame = frame;
    }

    public static double getDebugFrame() {
        return debugFrame;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        // isPressed() «съедает» нажатие: while, чтобы накопившиеся нажатия не срабатывали позже.
        while (TOGGLE.isPressed()) {
            if (playback != null && mc.player != null && ModConfig.pda.enabled) {
                playback.toggle();
            }
        }
        if (playback != null && (mc.player == null || mc.world == null || !mc.player.isEntityAlive())) {
            playback.reset();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (model == null || playback == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        ModConfig.Pda cfg = ModConfig.pda;
        if (!mc.isGamePaused()) {
            playback.update(dt * cfg.speed);
        }
        boolean frozen = !Double.isNaN(debugFrame);
        if (!cfg.enabled || mc.gameSettings.thirdPersonView != 0 || !(frozen || playback.isVisible())) {
            return;
        }
        event.setCanceled(true); // ванильную руку не рисуем: вместо неё наша сцена
        PdaRenderer.render(model, frozen ? debugFrame : playback.getFrame(), mc, cfg);
    }

    private PdaHandler() {
    }
}
