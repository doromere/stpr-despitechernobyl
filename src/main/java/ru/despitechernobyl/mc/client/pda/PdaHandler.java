package ru.despitechernobyl.mc.client.pda;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.MovementInput;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.input.Keyboard;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaClipId;
import ru.despitechernobyl.core.pda.PdaInertia;
import ru.despitechernobyl.core.pda.PdaPlayback;
import ru.despitechernobyl.core.pda.PdaStateMachine;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Управление 60 FPS 3D-ПДА от первого лица:
 *   P              — достать / убрать ПДА (в обычном режиме игрок свободно ходит и крутит камерой)
 *   ПКМ            — приблизить ПДА к глазам (включает курсор для кликов прямо по 3D-экрану) / отдалить
 *   Tab / Q / E    — переключение вкладок с 3D-анимацией пальца и кнопки
 *   ЛКМ            — клик по экрану в зуме (или нажатие кнопки карты в руках)
 *   Спринт         — выходит из зума, ПДА остаётся в руках
 *   Другое окно    — инвентарь / диалог автоматически убирают ПДА
 *   Урон           — ПДА не убирается, лишь лёгкий толчок инерции
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class PdaHandler {

    public static final KeyBinding TOGGLE = new KeyBinding(
            "key.despitechernobyl.pda_toggle", KeyConflictContext.IN_GAME, Keyboard.KEY_P,
            "key.categories.despitechernobyl");

    private static PdaV2Model v2Model;
    private static PdaStateMachine state;
    private static final PdaInertia INERTIA = new PdaInertia();

    /** Совместимость со старым одно-клиповым форматом, если pda_v2.json отсутствует. */
    private static PdaModel legacyModel;
    private static PdaPlayback legacyPlayback;

    private static long lastNanos = -1L;
    private static float lastYaw = Float.NaN;
    private static float lastPitch = Float.NaN;
    private static int lastHurtTime;
    private static boolean prevTabDown;
    private static boolean prevOneDown;
    private static boolean prevTwoDown;
    private static boolean prevThreeDown;
    private static boolean prevFourDown;
    private static boolean prevFiveDown;
    private static boolean prevSixDown;

    /** Отладочный кадр и клип (/dcpda frame N, /dcpda clip <имя>). */
    private static double debugFrame = Double.NaN;
    private static PdaClipId debugClip;

    public static void init() {
        ClientRegistry.registerKeyBinding(TOGGLE);
        // Мягкая миграция старых настроек от прошлого .glb (FOV 22.9° и тестовые shift 1.0/1.0).
        // НЕ вызываем ConfigManager.sync сразу после — в Forge 1.12.2 sync перечитывает .cfg обратно поверх полей.
        if (Math.abs(ModConfig.pda.fov - 22.9) < 0.05) {
            ModConfig.pda.fov = ModConfig.Pda.DEFAULT_FOV;
            if (Math.abs(ModConfig.pda.shiftX) > 0.5 || Math.abs(ModConfig.pda.shiftY) > 0.5) {
                ModConfig.pda.shiftX = 0.0;
                ModConfig.pda.shiftY = 0.0;
            }
        }
        v2Model = PdaModelLoader.loadV2();
        if (v2Model != null) {
            state = new PdaStateMachine(v2Model.fps, v2Model.frameCounts());
        } else {
            legacyModel = PdaModelLoader.load();
            if (legacyModel != null) {
                legacyPlayback = new PdaPlayback(legacyModel.fps, legacyModel.holdFrame);
            }
        }
    }

    public static PdaV2Model getV2Model() {
        return v2Model;
    }

    public static PdaStateMachine getState() {
        return state;
    }

    public static PdaModel getModel() {
        return legacyModel;
    }

    public static PdaPlayback getPlayback() {
        return legacyPlayback;
    }

    public static void setDebugFrame(double frame) {
        debugFrame = frame;
    }

    public static double getDebugFrame() {
        return debugFrame;
    }

    public static void setDebugClip(PdaClipId clip) {
        debugClip = clip;
    }

    public static PdaClipId getDebugClip() {
        return debugClip;
    }

    public static boolean isPdaVisible() {
        if (!ModConfig.pda.enabled) {
            return false;
        }
        if (!Double.isNaN(debugFrame) || debugClip != null) {
            return true;
        }
        if (state != null) {
            return state.isVisible();
        }
        return legacyPlayback != null && legacyPlayback.isVisible();
    }

    public static boolean isZoomedOrZoomingIn() {
        return state != null && state.isZoomedOrZoomingIn();
    }

    public static void togglePda() {
        if (state != null) {
            PdaClipId before = state.isVisible() ? state.getClip() : null;
            state.toggle();
            playTransitionSound(before, state.isVisible() ? state.getClip() : null);
        } else if (legacyPlayback != null) {
            legacyPlayback.toggle();
        }
    }

    public static void exitZoom() {
        if (state != null) {
            PdaClipId before = state.isVisible() ? state.getClip() : null;
            state.setZoom(false);
            playTransitionSound(before, state.isVisible() ? state.getClip() : null);
        }
    }

    public static void triggerTabAnim() {
        if (state != null && state.triggerTabNext()) {
            UiSounds.play(ModSounds.PDA_TAB, 0.70F, 1.03F);
        }
    }

    public static void triggerTabPrevAnim() {
        if (state != null && state.triggerTabPrev()) {
            UiSounds.play(ModSounds.PDA_TAB, 0.70F, 0.95F);
        }
    }

    public static void triggerMapClickAnim() {
        if (state != null && state.triggerMapClick()) {
            UiSounds.play(ModSounds.PDA_CLICK, 0.65F, 1.10F);
        }
    }

    private static void playTransitionSound(PdaClipId before, PdaClipId after) {
        if (after == null || after == before) {
            return;
        }
        switch (after) {
            case DRAW:
                UiSounds.play(ModSounds.PDA_DRAW, 0.75F, 1.0F);
                break;
            case HOLSTER:
                UiSounds.play(ModSounds.PDA_HOLSTER, 0.75F, 1.0F);
                break;
            case ZOOM_IN:
                UiSounds.play(ModSounds.PDA_ZOOM_IN, 0.55F, 1.0F);
                break;
            case ZOOM_OUT:
                UiSounds.play(ModSounds.PDA_ZOOM_OUT, 0.55F, 1.0F);
                break;
            default:
                break;
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();

        while (TOGGLE.isPressed()) {
            if (mc.player != null && ModConfig.pda.enabled) {
                togglePda();
            }
        }

        if (state == null) {
            if (legacyPlayback != null && (mc.player == null || mc.world == null || !mc.player.isEntityAlive())) {
                legacyPlayback.reset();
            }
            return;
        }

        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || !player.isEntityAlive()) {
            state.reset();
            INERTIA.reset();
            PdaRenderer.clearScreenCorners();
            lastYaw = Float.NaN;
            lastPitch = Float.NaN;
            lastHurtTime = 0;
            if (mc.currentScreen instanceof GuiPdaFocus) {
                mc.displayGuiScreen(null);
            }
            return;
        }

        // Открытие любого другого окна (инвентарь, диалог, меню, чат) автоматически убирает ПДА
        if (mc.currentScreen != null && !(mc.currentScreen instanceof GuiPdaFocus)) {
            PdaClipId before = state.isVisible() ? state.getClip() : null;
            state.forceHolster();
            playTransitionSound(before, state.isVisible() ? state.getClip() : null);
        }

        // Урон даёт лёгкий толчок инерции, но НЕ убирает ПДА
        if (player.hurtTime > lastHurtTime && state.isVisible()) {
            INERTIA.triggerDamageImpulse();
        }
        lastHurtTime = player.hurtTime;

        // Синхронизация прозрачного экрана фокуса мыши с режимом зума
        if (state.isZoomedOrZoomingIn() && mc.currentScreen == null) {
            mc.displayGuiScreen(new GuiPdaFocus());
        } else if (!state.isZoomedOrZoomingIn() && mc.currentScreen instanceof GuiPdaFocus) {
            mc.displayGuiScreen(null);
        }

        // Быстрое переключение вкладок в руках (без зума): Tab / Shift+Tab / 1–6 (не мешает E-инвентарю и Q-выбросу)
        boolean inHandFree = state.isVisible() && !state.isZoomedOrZoomingIn() && mc.currentScreen == null;
        boolean tabDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_TAB);
        boolean oneDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_1);
        boolean twoDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_2);
        boolean threeDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_3);
        boolean fourDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_4);
        boolean fiveDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_5);
        boolean sixDown = inHandFree && Keyboard.isKeyDown(Keyboard.KEY_6);
        if (tabDown && !prevTabDown) {
            boolean shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
            if (shift) {
                PdaScreenUi.prevTab();
                triggerTabPrevAnim();
            } else {
                PdaScreenUi.nextTab();
                triggerTabAnim();
            }
        } else {
            int wantTab = -1;
            if (oneDown && !prevOneDown) wantTab = PdaScreenUi.TAB_PROFILE;
            else if (twoDown && !prevTwoDown) wantTab = PdaScreenUi.TAB_MAP;
            else if (threeDown && !prevThreeDown) wantTab = PdaScreenUi.TAB_QUESTS;
            else if (fourDown && !prevFourDown) wantTab = PdaScreenUi.TAB_GUIDE;
            else if (fiveDown && !prevFiveDown) wantTab = PdaScreenUi.TAB_MAIL;
            else if (sixDown && !prevSixDown) wantTab = PdaScreenUi.TAB_AUCTION;
            if (wantTab >= 0 && wantTab != PdaScreenUi.getActiveTab()) {
                boolean forward = wantTab > PdaScreenUi.getActiveTab();
                PdaScreenUi.setTab(wantTab);
                if (forward) {
                    triggerTabAnim();
                } else {
                    triggerTabPrevAnim();
                }
            }
        }
        prevTabDown = tabDown;
        prevOneDown = oneDown;
        prevTwoDown = twoDown;
        prevThreeDown = threeDown;
        prevFourDown = fourDown;
        prevFiveDown = fiveDown;
        prevSixDown = sixDown;
    }

    /** Скрываем центральный прицел Minecraft, пока персонаж держит ПДА в руках или в зуме. */
    @SubscribeEvent
    public static void onRenderOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.CROSSHAIRS && isPdaVisible()) {
            event.setCanceled(true);
        }
    }

    /**
     * Разрешаем полноценно ходить, прыгать, приседать и бегать (спринт) при приближённом ПДА (GuiPdaFocus),
     * если игрок сейчас не печатает в строке поиска Справочника.
     */
    @SubscribeEvent
    public static void onInputUpdate(InputUpdateEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.currentScreen instanceof GuiPdaFocus) || PdaScreenUi.isTextInputFocused() || mc.player == null) {
            return;
        }
        MovementInput input = event.getMovementInput();
        boolean fwd = isGameKeyDown(mc.gameSettings.keyBindForward);
        boolean back = isGameKeyDown(mc.gameSettings.keyBindBack);
        boolean left = isGameKeyDown(mc.gameSettings.keyBindLeft);
        boolean right = isGameKeyDown(mc.gameSettings.keyBindRight);
        boolean jump = isGameKeyDown(mc.gameSettings.keyBindJump);
        boolean sneak = isGameKeyDown(mc.gameSettings.keyBindSneak);
        boolean sprint = isGameKeyDown(mc.gameSettings.keyBindSprint);

        input.forwardKeyDown = fwd;
        input.backKeyDown = back;
        input.leftKeyDown = left;
        input.rightKeyDown = right;
        input.moveForward = (fwd ? 1.0F : 0.0F) - (back ? 1.0F : 0.0F);
        input.moveStrafe = (left ? 1.0F : 0.0F) - (right ? 1.0F : 0.0F);
        input.jump = jump;
        input.sneak = sneak;
        if (sneak) {
            input.moveForward *= 0.3F;
            input.moveStrafe *= 0.3F;
        }
        if (fwd && sprint && !sneak && mc.player.getFoodStats().getFoodLevel() > 6) {
            mc.player.setSprinting(true);
        } else if (!fwd) {
            mc.player.setSprinting(false);
        }
    }

    private static boolean isGameKeyDown(KeyBinding kb) {
        int code = kb.getKeyCode();
        return code > 0 && Keyboard.isKeyDown(code);
    }

    @SubscribeEvent
    public static void onMouseEvent(MouseEvent event) {
        if (state == null || !state.isVisible() || !ModConfig.pda.enabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null || mc.player == null) {
            return;
        }
        if (event.getButton() == 1 && event.isButtonstate()) {
            // ПКМ в обычном режиме ПДА -> приблизить к глазам (отменяем ванильный ПКМ предмета/блока)
            event.setCanceled(true);
            PdaClipId before = state.getClip();
            state.toggleZoom();
            playTransitionSound(before, state.getClip());
        } else if (event.getButton() == 0 && event.isButtonstate()) {
            // ЛКМ в обычном режиме ПДА -> нажать кнопку на ПДА (отменяем удар рукой)
            event.setCanceled(true);
            triggerMapClickAnim();
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) * 1e-9);
        lastNanos = now;
        ModConfig.Pda cfg = ModConfig.pda;

        if (v2Model != null && state != null) {
            if (!mc.isGamePaused()) {
                PdaClipId before = state.isVisible() ? state.getClip() : null;
                state.update(dt * cfg.speed);
                playTransitionSound(before, state.isVisible() ? state.getClip() : null);
                updateInertia(mc.player, dt);
            }
            boolean frozen = !Double.isNaN(debugFrame) || debugClip != null;
            if (!cfg.enabled || mc.gameSettings.thirdPersonView != 0 || !(frozen || state.isVisible())) {
                PdaRenderer.clearScreenCorners();
                return;
            }
            event.setCanceled(true);

            PdaClipId activeClip = debugClip != null ? debugClip : state.getClip();
            double activeFrame = !Double.isNaN(debugFrame) ? debugFrame
                    : (debugClip != null ? (state.getFrame() % Math.max(1, v2Model.clip(debugClip).frames - 1)) : state.getFrame());
            PdaClipId prevClip = frozen ? null : state.getPreviousClip();
            double prevFrame = frozen ? 0.0 : state.getPreviousFrame();
            double fadeWeight = frozen ? 1.0 : state.getCrossFadeWeight();
            double zoomBlend = frozen ? (activeClip.zoomed ? 1.0 : 0.0) : state.getZoomBlend();
            double screenPower = frozen ? 1.0 : state.getScreenPower();

            // Сначала рисуем живой 2D-интерфейс в FBO, потом 3D-ПДА с этой текстурой на экране
            PdaScreenUi.renderToFbo(mc, screenPower, zoomBlend > 0.5);
            PdaRenderer.renderV2(v2Model, activeClip, activeFrame, prevClip, prevFrame, fadeWeight,
                    zoomBlend, screenPower, frozen ? null : INERTIA, PdaScreenUi.textureId(), mc, cfg);
            return;
        }

        // Резервный путь для старой модели (если pda_v2.json не найден)
        if (legacyModel == null || legacyPlayback == null) {
            return;
        }
        if (!mc.isGamePaused()) {
            legacyPlayback.update(dt * cfg.speed);
        }
        boolean frozen = !Double.isNaN(debugFrame);
        if (!cfg.enabled || mc.gameSettings.thirdPersonView != 0 || !(frozen || legacyPlayback.isVisible())) {
            return;
        }
        event.setCanceled(true);
        PdaRenderer.render(legacyModel, frozen ? debugFrame : legacyPlayback.getFrame(), mc, cfg);
    }

    private static void updateInertia(EntityPlayerSP player, double dt) {
        if (player == null || dt <= 0.0) {
            return;
        }
        float yaw = player.rotationYaw;
        float pitch = player.rotationPitch;
        double dYaw = Float.isNaN(lastYaw) ? 0.0 : wrapDegrees(yaw - lastYaw);
        double dPitch = Float.isNaN(lastPitch) ? 0.0 : (pitch - lastPitch);
        lastYaw = yaw;
        lastPitch = pitch;

        double strafe = player.movementInput != null ? player.movementInput.moveStrafe : 0.0;
        double forward = player.movementInput != null ? player.movementInput.moveForward : 0.0;
        double horizSpeed = Math.hypot(player.motionX, player.motionZ);
        INERTIA.update(dt, dYaw, dPitch, strafe, forward, horizSpeed, player.motionY, player.onGround, player.isSprinting());
    }

    private static double wrapDegrees(double deg) {
        double d = deg % 360.0;
        if (d >= 180.0) {
            d -= 360.0;
        }
        if (d < -180.0) {
            d += 360.0;
        }
        return d;
    }

    private PdaHandler() {
    }
}
