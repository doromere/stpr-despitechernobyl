package ru.despitechernobyl.mc.client.scene;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.InputUpdateEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.scene.SceneDefinition;
import ru.despitechernobyl.core.scene.SceneMode;
import ru.despitechernobyl.core.scene.ScenePlaybackMath;
import ru.despitechernobyl.core.scene.SceneShot;
import ru.despitechernobyl.core.scene.SceneShotType;
import ru.despitechernobyl.mc.client.npc.GuiNpcDialog;
import ru.despitechernobyl.mc.client.ui.UiFont;
import ru.despitechernobyl.mc.network.ModNetwork;
import ru.despitechernobyl.mc.network.PacketSceneControl;

/**
 * Клиентский проигрыватель скриптовых сцен (мини-катсцен):
 * - два режима: Внутри диалога (скрывает кнопки ответа, наводит камеру и плавно возвращает) и Полноэкранная катсцена
 *   (скрывает HUD/руку, рисует опциональные кинополосы и субтитры шрифтом Inter);
 * - плавный наезд/поворот на NPC/точку и свободный пролёт камеры по точкам (через клиентскую камеру-сущность);
 * - блокирует движение и вращение камеры, пропуск запрещён; без жестов NPC и без тряски камеры.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class ClientScenePlayer {

    private static SceneDefinition activeScene;
    private static int dialogNpcEntityId = -1;
    private static int[] resolvedNpcIds = new int[0];
    private static long startNanos;
    private static int lastTriggeredShot = -1;

    // Исходное состояние камеры игрока при старте сцены
    private static double origCamX, origCamY, origCamZ;
    private static float origYaw, origPitch, origFov = 70.0F;
    private static int origThirdPerson = 0;

    // Текущая точка начала текущего кадра для плавного перехода между кадрами
    private static double fromX, fromY, fromZ;
    private static float fromYaw, fromPitch, fromFov;
    private static double curX, curY, curZ;
    private static float curYaw, curPitch, curFov = 70.0F;
    private static float curFadeAlpha;
    private static float curLetterbox;
    private static String curSpeaker = "";
    private static String curSubtitle = "";
    private static boolean returnStartCaptured;

    // Клиентская сущность-камера для свободных пролётов FLY_POINT
    private static EntityLiving cameraDummy;

    private ClientScenePlayer() {
    }

    public static boolean isActive() {
        return activeScene != null;
    }

    public static boolean isFullscreenActive() {
        return activeScene != null && activeScene.getMode() == SceneMode.FULLSCREEN;
    }

    public static boolean isInDialogActive() {
        return activeScene != null && activeScene.getMode() == SceneMode.IN_DIALOG;
    }

    public static String getCurrentSpeaker() {
        return curSpeaker;
    }

    public static String getCurrentSubtitle() {
        return curSubtitle;
    }

    public static void start(SceneDefinition scene, int dlgNpcId, String returnNodeId, int[] npcIds) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || scene == null || scene.getShots().isEmpty()) {
            return;
        }
        cleanupCameraEntity(mc);

        activeScene = scene;
        dialogNpcEntityId = dlgNpcId;
        resolvedNpcIds = npcIds == null ? new int[0] : npcIds;
        startNanos = System.nanoTime();
        lastTriggeredShot = -1;
        returnStartCaptured = false;

        EntityPlayerSP p = mc.player;
        origCamX = p.posX;
        origCamY = p.posY + p.getEyeHeight();
        origCamZ = p.posZ;
        origYaw = p.rotationYaw;
        origPitch = p.rotationPitch;
        origFov = mc.gameSettings.fovSetting;
        origThirdPerson = mc.gameSettings.thirdPersonView;
        mc.gameSettings.thirdPersonView = 0;

        fromX = curX = origCamX;
        fromY = curY = origCamY;
        fromZ = curZ = origCamZ;
        fromYaw = curYaw = origYaw;
        fromPitch = curPitch = origPitch;
        fromFov = curFov = origFov;
        curFadeAlpha = 0.0F;
        curLetterbox = 0.0F;
        curSpeaker = "";
        curSubtitle = "";

        if (scene.getMode() == SceneMode.FULLSCREEN && mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        }
    }

    public static void stop(boolean notifyServer) {
        if (activeScene == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        cleanupCameraEntity(mc);
        if (mc.player != null) {
            mc.player.rotationYaw = origYaw;
            mc.player.prevRotationYaw = origYaw;
            mc.player.rotationPitch = origPitch;
            mc.player.prevRotationPitch = origPitch;
        }
        mc.gameSettings.thirdPersonView = origThirdPerson;
        activeScene = null;
        curFadeAlpha = 0.0F;
        curLetterbox = 0.0F;
        curSpeaker = "";
        curSubtitle = "";
        if (notifyServer) {
            ModNetwork.CHANNEL.sendToServer(PacketSceneControl.finished());
        }
    }

    private static void cleanupCameraEntity(Minecraft mc) {
        if (mc != null && mc.player != null && mc.getRenderViewEntity() != mc.player) {
            mc.setRenderViewEntity(mc.player);
        }
        cameraDummy = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || activeScene == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            stop(false);
            return;
        }

        double elapsed = (System.nanoTime() - startNanos) / 1.0e9;
        ScenePlaybackMath.Sample sample = ScenePlaybackMath.sample(activeScene, elapsed);
        if (sample.finished) {
            stop(true);
            return;
        }

        curFadeAlpha = sample.fadeAlpha;
        curLetterbox = sample.letterboxFactor;

        if (sample.returning) {
            if (!returnStartCaptured) {
                fromX = curX;
                fromY = curY;
                fromZ = curZ;
                fromYaw = curYaw;
                fromPitch = curPitch;
                fromFov = curFov;
                returnStartCaptured = true;
            }
            cleanupCameraEntity(mc);
            float k = ScenePlaybackMath.smoothstep(sample.returnProgress);
            curYaw = ScenePlaybackMath.lerpAngle(fromYaw, origYaw, k);
            curPitch = ScenePlaybackMath.lerpFloat(fromPitch, origPitch, k);
            curFov = ScenePlaybackMath.lerpFloat(fromFov, origFov, k);
            applyToPlayerLook(player, curYaw, curPitch);
            curSpeaker = "";
            curSubtitle = "";
            return;
        }

        SceneShot shot = activeScene.getShots().get(sample.shotIndex);
        if (sample.shotIndex != lastTriggeredShot) {
            fromX = curX;
            fromY = curY;
            fromZ = curZ;
            fromYaw = curYaw;
            fromPitch = curPitch;
            fromFov = curFov;
            lastTriggeredShot = sample.shotIndex;
            playShotSound(mc, shot.getSoundId());
        }

        curSpeaker = shot.getSpeaker();
        curSubtitle = shot.getSubtitle();

        float k = ScenePlaybackMath.smoothstep(sample.shotProgress);
        if (shot.getType() == SceneShotType.FLY_POINT) {
            curX = ScenePlaybackMath.lerp(fromX, shot.getCamX(), k);
            curY = ScenePlaybackMath.lerp(fromY, shot.getCamY(), k);
            curZ = ScenePlaybackMath.lerp(fromZ, shot.getCamZ(), k);
            curYaw = ScenePlaybackMath.lerpAngle(fromYaw, shot.getCamYaw(), k);
            curPitch = ScenePlaybackMath.lerpFloat(fromPitch, shot.getCamPitch(), k);
            curFov = ScenePlaybackMath.lerpFloat(fromFov, shot.getFov(), k);
            applyCameraEntity(mc, curX, curY, curZ, curYaw, curPitch);
        } else {
            cleanupCameraEntity(mc);
            double eyeX = player.posX;
            double eyeY = player.posY + player.getEyeHeight();
            double eyeZ = player.posZ;
            double tx = shot.getTargetX();
            double ty = shot.getTargetY();
            double tz = shot.getTargetZ();

            if (shot.getType() == SceneShotType.LOOK_AT_NPC
                    && sample.shotIndex < resolvedNpcIds.length && resolvedNpcIds[sample.shotIndex] > 0) {
                Entity target = mc.world.getEntityByID(resolvedNpcIds[sample.shotIndex]);
                if (target != null && !target.isDead) {
                    tx = target.posX;
                    ty = target.posY + target.getEyeHeight() * 0.85;
                    tz = target.posZ;
                }
            }

            float targetYaw = ScenePlaybackMath.lookAtYaw(eyeX, eyeZ, tx, tz);
            float targetPitch = ScenePlaybackMath.lookAtPitch(eyeX, eyeY, eyeZ, tx, ty, tz);
            curX = eyeX;
            curY = eyeY;
            curZ = eyeZ;
            curYaw = ScenePlaybackMath.lerpAngle(fromYaw, targetYaw, k);
            curPitch = ScenePlaybackMath.lerpFloat(fromPitch, targetPitch, k);
            curFov = ScenePlaybackMath.lerpFloat(fromFov, shot.getFov(), k);
            applyToPlayerLook(player, curYaw, curPitch);
        }
    }

    private static void applyToPlayerLook(EntityPlayerSP player, float yaw, float pitch) {
        player.rotationYaw = yaw;
        player.prevRotationYaw = yaw;
        player.rotationPitch = pitch;
        player.prevRotationPitch = pitch;
    }

    private static void applyCameraEntity(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        if (cameraDummy == null || cameraDummy.world != mc.world) {
            cameraDummy = new EntityLiving(mc.world) {
                @Override
                public float getEyeHeight() {
                    return 0.0F;
                }
            };
            cameraDummy.noClip = true;
            cameraDummy.setInvisible(true);
            cameraDummy.setSilent(true);
        }
        cameraDummy.posX = cameraDummy.prevPosX = cameraDummy.lastTickPosX = x;
        cameraDummy.posY = cameraDummy.prevPosY = cameraDummy.lastTickPosY = y;
        cameraDummy.posZ = cameraDummy.prevPosZ = cameraDummy.lastTickPosZ = z;
        cameraDummy.rotationYaw = cameraDummy.prevRotationYaw = yaw;
        cameraDummy.rotationYawHead = cameraDummy.prevRotationYawHead = yaw;
        cameraDummy.rotationPitch = cameraDummy.prevRotationPitch = pitch;
        if (mc.getRenderViewEntity() != cameraDummy) {
            mc.setRenderViewEntity(cameraDummy);
        }
    }

    private static void playShotSound(Minecraft mc, String soundId) {
        if (soundId == null || soundId.trim().isEmpty()) {
            return;
        }
        try {
            SoundEvent se = SoundEvent.REGISTRY.getObject(new ResourceLocation(soundId.trim()));
            if (se != null) {
                mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(se, 1.0F));
            }
        } catch (Throwable ignored) {
        }
    }

    /** Полная блокировка движения игрока на время сцены (нельзя ходить и прыгать). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInputUpdate(InputUpdateEvent event) {
        if (!isActive()) {
            return;
        }
        event.getMovementInput().moveForward = 0.0F;
        event.getMovementInput().moveStrafe = 0.0F;
        event.getMovementInput().forwardKeyDown = false;
        event.getMovementInput().backKeyDown = false;
        event.getMovementInput().leftKeyDown = false;
        event.getMovementInput().rightKeyDown = false;
        event.getMovementInput().jump = false;
        event.getMovementInput().sneak = false;
    }

    /** Не даём открывать посторонние экраны в полноэкранной катсцене (пропуск запрещён). */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (isFullscreenActive() && mc.currentScreen != null) {
            mc.displayGuiScreen(null);
        } else if (isInDialogActive() && mc.currentScreen != null && !(mc.currentScreen instanceof GuiNpcDialog)) {
            mc.displayGuiScreen(null);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        if (!isActive()) {
            return;
        }
        event.setRoll(0.0F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(EntityViewRenderEvent.FOVModifier event) {
        if (!isActive()) {
            return;
        }
        event.setFOV(curFov);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderHand(RenderHandEvent event) {
        if (isActive()) {
            event.setCanceled(true);
        }
    }

    /** Отрисовка кинополос, субтитров шрифтом Inter и плавного затемнения в RenderGameOverlayEvent.Pre (ALL). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (!isActive() || event.getType() != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        ScaledResolution sr = event.getResolution();
        int sw = sr.getScaledWidth();
        int sh = sr.getScaledHeight();

        if (isFullscreenActive()) {
            event.setCanceled(true);
            drawCinemaOverlay(mc, sw, sh);
        } else if (curFadeAlpha > 0.005F) {
            drawFadeOverlay(sw, sh, curFadeAlpha);
        }
    }

    private static void drawCinemaOverlay(Minecraft mc, int sw, int sh) {
        int sf = new ScaledResolution(mc).getScaleFactor();
        double cs = Math.min(mc.displayWidth / 1920.0, mc.displayHeight / 1080.0) / sf;
        double offX = (sw - 1920.0 * cs) / 2.0;
        double offY = (sh - 1080.0 * cs) / 2.0;
        UiFont.setPixelSnap(ClientScenePlayer.class, (float) (cs * sf), (float) (offX * sf), (float) (offY * sf));

        // 1. Чёрные кинополосы сверху и снизу
        if (curLetterbox > 0.005F) {
            int barH = Math.round(sh * 0.115F * curLetterbox);
            if (barH > 0) {
                Gui.drawRect(0, 0, sw, barH, 0xFF000000);
                Gui.drawRect(0, sh - barH, sw, sh, 0xFF000000);
            }
        }

        // 2. Субтитры шрифтом Inter внизу по центру
        if (!curSubtitle.isEmpty() || !curSpeaker.isEmpty()) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(offX, offY, 0.0);
            GlStateManager.scale(cs, cs, 1.0);

            List<String> lines = wrapLines(curSubtitle, 1180.0F, 21.0F);
            int boxH = (curSpeaker.isEmpty() ? 0 : 30) + lines.size() * 30 + 26;
            int y1 = 1044;
            int y0 = y1 - boxH;
            int x0 = 330;
            int x1 = 1590;

            Gui.drawRect(x0, y0, x1, y1, 0xB80A0C0F);
            Gui.drawRect(x0, y0, x1, y0 + 1, 0x66FFFFFF);

            float ty = y0 + 14;
            if (!curSpeaker.isEmpty()) {
                UiFont bold = UiFont.bold();
                float w = bold.width(curSpeaker, 17.0F, 0.6F);
                bold.draw(curSpeaker, 960.0F - w / 2.0F, ty, 17.0F, 0xFFFFFFFF, 0.6F);
                ty += 30;
            }
            UiFont reg = UiFont.regular();
            for (String ln : lines) {
                float w = reg.width(ln, 20.5F, 0.2F);
                reg.draw(ln, 960.0F - w / 2.0F, ty, 20.5F, 0xFFE8E8E8, 0.2F);
                ty += 30;
            }
            GlStateManager.popMatrix();
        }

        // 3. Плавное затемнение экрана (fade in / fade out)
        if (curFadeAlpha > 0.005F) {
            drawFadeOverlay(sw, sh, curFadeAlpha);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawFadeOverlay(int sw, int sh, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        if (a > 0) {
            Gui.drawRect(0, 0, sw, sh, (a << 24));
        }
    }

    private static List<String> wrapLines(String text, float maxW, float size) {
        List<String> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return out;
        }
        UiFont f = UiFont.regular();
        String[] words = text.trim().split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String candidate = cur.length() == 0 ? w : (cur + " " + w);
            if (cur.length() > 0 && f.width(candidate, size, 0.2F) > maxW) {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            } else {
                cur.setLength(0);
                cur.append(candidate);
            }
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }

    @SubscribeEvent
    public static void onWorldUnload(WorldEvent.Unload event) {
        if (event.getWorld() != null && event.getWorld().isRemote) {
            stop(false);
        }
    }

    @SubscribeEvent
    public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> stop(false));
    }
}
