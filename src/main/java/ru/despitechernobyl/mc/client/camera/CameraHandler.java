package ru.despitechernobyl.mc.client.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.camera.CameraOffset;
import ru.despitechernobyl.core.camera.HeadMotionInput;
import ru.despitechernobyl.core.camera.HeadMotionModel;
import ru.despitechernobyl.core.camera.HeadMotionSettings;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Адаптер между Minecraft и моделью движений головы (core/camera).
 *
 *  1) каждый игровой тик собираем, что делает игрок, и просим модель посчитать поправку;
 *  2) каждый кадр смешиваем поправки двух последних тиков (плавность) и добавляем к камере.
 *
 * Поправка визуальная: реальный взгляд игрока (прицел, попадания) не меняется.
 * Подробности по API Minecraft 1.12.2 (порядок применения, знаки углов) — docs/11-camera-module.md.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class CameraHandler {

    /** Переключатель эффектов. IN_GAME: нажатия не копятся, пока открыт чат или меню. */
    public static final KeyBinding TOGGLE = new KeyBinding(
            "key.despitechernobyl.camera_toggle", KeyConflictContext.IN_GAME, Keyboard.KEY_F7,
            "key.categories.despitechernobyl");

    private static final HeadMotionModel MODEL = new HeadMotionModel();
    private static final HeadMotionInput INPUT = new HeadMotionInput();
    private static final HeadMotionSettings SETTINGS = new HeadMotionSettings();

    private static CameraOffset previous = CameraOffset.ZERO;
    private static CameraOffset current = CameraOffset.ZERO;

    private static boolean haveLastRotation;
    private static float lastYaw;
    private static float lastPitch;

    /** Вызывается один раз при запуске клиента (ClientProxy.init). */
    public static void registerKeys() {
        ClientRegistry.registerKeyBinding(TOGGLE);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        handleToggleKey(mc);

        EntityPlayerSP player = mc.player;
        // Тики идут и в главном меню, и на паузе: тогда ничего не считаем.
        if (player == null || mc.world == null) {
            clearState();
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        if (!ModConfig.camera.enabled) {
            clearState();
            return;
        }
        readSettings(ModConfig.camera);
        readInput(player);
        previous = current;
        current = MODEL.tick(INPUT, SETTINGS);
    }

    /**
     * Стандартное покачивание Minecraft считается раньше нашего события и складывается с ним.
     * Чтобы не было «двойного» покачивания, перед отрисовкой кадра обнуляем его амплитуды.
     * Настройку игрока «Покачивание камеры» (она сохраняется в options.txt) мы не трогаем.
     */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        ModConfig.Camera cfg = ModConfig.camera;
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player != null && cfg.enabled && cfg.disableVanillaBobbing) {
            player.cameraYaw = 0.0F;
            player.prevCameraYaw = 0.0F;
            player.cameraPitch = 0.0F;
            player.prevCameraPitch = 0.0F;
        }
    }

    @SubscribeEvent
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        // Только вид от первого лица, только наш игрок, не во сне (с кроватью оси меняются) и не в окне диалога с NPC.
        if (!ModConfig.camera.enabled || player == null || event.getEntity() != player
                || mc.gameSettings.thirdPersonView != 0 || player.isPlayerSleeping()
                || ru.despitechernobyl.mc.client.npc.NpcDialogCamera.isDialogueOpen()) {
            return;
        }
        // partialTicks берём из события: на паузе игра замораживает его, и картинка не дрожит.
        CameraOffset o = CameraOffset.lerp(previous, current, (float) event.getRenderPartialTicks());
        // Только прибавляем: другие моды тоже могут менять камеру.
        event.setPitch(event.getPitch() + o.pitch);
        event.setYaw(event.getYaw() + o.yaw);
        event.setRoll(event.getRoll() + o.roll);
        // Сдвиг камеры вниз: в системе координат экрана мир едет вверх.
        if (o.down != 0.0F) {
            GlStateManager.translate(0.0F, o.down, 0.0F);
        }
    }

    private static void handleToggleKey(Minecraft mc) {
        // isPressed() «съедает» одно нажатие, поэтому while: накопившиеся нажатия не сработают позже.
        while (TOGGLE.isPressed()) {
            ModConfig.camera.enabled = !ModConfig.camera.enabled;
            ConfigManager.sync(Reference.MOD_ID, Config.Type.INSTANCE);
            if (mc.player != null) {
                mc.player.sendStatusMessage(new TextComponentTranslation(ModConfig.camera.enabled
                        ? "msg.despitechernobyl.camera.on" : "msg.despitechernobyl.camera.off"), true);
            }
        }
    }

    private static void readSettings(ModConfig.Camera cfg) {
        SETTINGS.intensity = cfg.intensity;
        SETTINGS.walkBob = cfg.walkBob;
        SETTINGS.verticalBob = cfg.verticalBob;
        SETTINGS.breathing = cfg.breathing;
        SETTINGS.strafeLean = cfg.strafeLean;
        SETTINGS.turnLean = cfg.turnLean;
        SETTINGS.turnInertia = cfg.turnInertia;
        SETTINGS.landing = cfg.landing;
    }

    /** Переводит состояние игрока в понятные модели числа (блоки и градусы за тик). */
    private static void readInput(EntityPlayerSP player) {
        // Реальное смещение за тик: игрок, упирающийся в стену, не «идёт».
        double dx = player.posX - player.prevPosX;
        double dy = player.posY - player.prevPosY;
        double dz = player.posZ - player.prevPosZ;
        double yawRad = Math.toRadians(player.rotationYaw);

        INPUT.horizontalSpeed = Math.sqrt(dx * dx + dz * dz);
        // Вправо относительно взгляда: (-cos(yaw), -sin(yaw)). Взгляд вперёд: (-sin(yaw), cos(yaw)).
        INPUT.strafeSpeed = dx * -Math.cos(yawRad) + dz * -Math.sin(yawRad);
        INPUT.verticalVelocity = dy;
        INPUT.onGround = player.onGround;
        INPUT.sprinting = player.isSprinting();
        INPUT.sneaking = player.isSneaking();
        INPUT.active = player.isEntityAlive() && !player.isRiding() && !player.isElytraFlying()
                && !player.capabilities.isFlying && !player.isInWater() && !player.isInLava()
                && !player.isOnLadder() && !player.isPlayerSleeping();

        if (haveLastRotation) {
            // rotationYaw не ограничен 360, поэтому разницу всегда приводим к диапазону -180..180.
            INPUT.yawDelta = MathHelper.wrapDegrees(player.rotationYaw - lastYaw);
            INPUT.pitchDelta = player.rotationPitch - lastPitch;
        } else {
            INPUT.yawDelta = 0;
            INPUT.pitchDelta = 0;
        }
        lastYaw = player.rotationYaw;
        lastPitch = player.rotationPitch;
        haveLastRotation = true;
    }

    private static void clearState() {
        MODEL.reset();
        previous = CameraOffset.ZERO;
        current = CameraOffset.ZERO;
        haveLastRotation = false;
    }

    private CameraHandler() {
    }
}
