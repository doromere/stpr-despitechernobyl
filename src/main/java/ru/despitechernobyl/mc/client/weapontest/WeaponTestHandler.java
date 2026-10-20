package ru.despitechernobyl.mc.client.weapontest;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.client.pda.PdaModel;
import ru.despitechernobyl.mc.client.pda.PdaModelLoader;
import ru.despitechernobyl.mc.client.pda.PdaRenderer;

/**
 * ВРЕМЕННЫЙ показ оружия из .glb вместо ванильной руки (команда /dcgun). Нужен, чтобы посмотреть модель и её анимацию в игре.
 * Удаляется целиком вместе с папкой weapon_test (см. docs/18-weapon-test.md).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class WeaponTestHandler {

    private static final String PATH = "/assets/" + Reference.MOD_ID + "/weapon_test/weapon.json";
    private static final String TEXTURES = "textures/weapon_test/";

    private static PdaModel model;
    private static boolean loadTried;

    static boolean visible;
    static int camera;
    static double speed = 1.0;
    static double fov = 0.0; // 0: поле зрения выбранной камеры
    static double shiftX;
    static double shiftY;
    static double light = 0.8;
    /** Зафиксированный кадр или NaN (проигрывается по кругу). */
    static double frozenFrame = Double.NaN;
    private static double time;
    private static long lastNanos = -1L;

    /** Загружает модель при первом обращении (если файла нет, команда сообщит об этом). */
    static PdaModel model() {
        if (!loadTried) {
            loadTried = true;
            model = PdaModelLoader.load(PATH, TEXTURES);
        }
        return model;
    }

    static double frameNow() {
        return Double.isNaN(frozenFrame) ? model.frames > 1 ? (time * model.fps) % model.frames : 0.0 : frozenFrame;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (!visible || model == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        if (!mc.isGamePaused()) {
            time += dt * speed;
        }
        if (mc.gameSettings.thirdPersonView != 0 || model.cameras.isEmpty()) {
            return;
        }
        PdaModel.Camera cam = model.cameras.get(Math.floorMod(camera, model.cameras.size()));
        event.setCanceled(true);
        PdaRenderer.render(model, frameNow(), mc, cam.track, fov > 0 ? fov : cam.fovY, shiftX, shiftY, light);
    }

    private WeaponTestHandler() {
    }
}
