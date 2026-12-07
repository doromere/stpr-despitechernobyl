package ru.despitechernobyl.mc.client.npc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.DialogCameraMath;

/**
 * Управляет камерой и разворотом NPC на клиенте, пока открыто окно диалога ({@link GuiNpcDialog}).
 * Поворачивает самого игрока ({@code rotationYaw}/{@code rotationPitch}), а не только сдвигает матрицу
 * в {@code CameraSetup} — благодаря этому пирамида видимости чанков ({@code RenderGlobal.setupTerrain})
 * полностью совпадает со взглядом и чанки по бокам/сзади не обрезаются.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class NpcDialogCamera {

    private static float blend;
    private static long lastNanos;
    private static boolean wasActive;
    private static float startYaw;
    private static float startPitch;
    private static float lastFocusDist = 3.0F;

    private NpcDialogCamera() {
    }

    /** Истина, пока открыто окно диалога с живым NPC в пределах мира. */
    public static boolean isDialogueOpen() {
        Minecraft mc = Minecraft.getMinecraft();
        return mc.currentScreen instanceof GuiNpcDialog && targetNpc() != null;
    }

    public static float getBlend() {
        return blend;
    }

    public static float getFocusDistance() {
        return lastFocusDist;
    }

    public static Entity targetNpc() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            return null;
        }
        int id = ClientNpcState.getEntityId();
        if (id <= 0) {
            return null;
        }
        Entity e = mc.world.getEntityByID(id);
        return e != null && !e.isDead ? e : null;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0F : Math.min(0.1F, (now - lastNanos) / 1.0e9F);
        lastNanos = now;

        Minecraft mc = Minecraft.getMinecraft();
        if (ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isActive()) {
            return; // на время скриптовой сцены камерой управляет ClientScenePlayer
        }
        EntityPlayerSP player = mc.player;
        Entity npc = targetNpc();
        boolean active = isDialogueOpen() && player != null && npc != null;
        if (active && !wasActive && player != null) {
            startYaw = player.rotationYaw;
            startPitch = player.rotationPitch;
            blend = 0.0F;
        }
        wasActive = active;

        float step = dt / DialogCameraMath.DEFAULT_BLEND_SECONDS;
        if (active) {
            blend = Math.min(1.0F, blend + step);
        } else {
            blend = Math.max(0.0F, blend - step);
            return;
        }

        if (mc.gameSettings.thirdPersonView != 0) {
            return;
        }

        double px = player.posX;
        double py = player.posY + player.getEyeHeight();
        double pz = player.posZ;
        double nx = npc.posX;
        double ny = npc.posY + npc.getEyeHeight() * 0.85;
        double nz = npc.posZ;

        DialogCameraMath.Framing f = DialogCameraMath.frameLeft(
                px, py, pz, nx, ny, nz, DialogCameraMath.DEFAULT_LEFT_FRAME_YAW_DEG);
        lastFocusDist = f.distance;

        float k = DialogCameraMath.smoothstep(blend);
        float yaw = DialogCameraMath.lerpAngle(startYaw, f.yaw, k);
        float pitch = startPitch + (f.pitch - startPitch) * k;

        player.rotationYaw = yaw;
        player.prevRotationYaw = yaw;
        player.rotationPitch = pitch;
        player.prevRotationPitch = pitch;
    }

    /** Плавно доворачивает голову и тело NPC к игроку на клиенте во время разговора. */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !isDialogueOpen()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isActive()) {
            return; // на время скриптовой сцены камерой управляет ClientScenePlayer
        }
        EntityPlayerSP player = mc.player;
        Entity npc = targetNpc();
        if (player == null || !(npc instanceof EntityLivingBase)) {
            return;
        }
        EntityLivingBase living = (EntityLivingBase) npc;
        float targetYaw = DialogCameraMath.faceYaw(npc.posX, npc.posZ, player.posX, player.posZ);
        living.rotationYawHead = DialogCameraMath.lerpAngle(living.rotationYawHead, targetYaw, 0.35F);
        living.renderYawOffset = DialogCameraMath.lerpAngle(living.renderYawOffset, targetYaw, 0.25F);
        living.rotationYaw = living.renderYawOffset;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        if (blend <= 0.001F || !isDialogueOpen()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || event.getEntity() != mc.player || mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        float k = DialogCameraMath.smoothstep(blend);
        event.setRoll(event.getRoll() * (1.0F - k));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(EntityViewRenderEvent.FOVModifier event) {
        if (blend <= 0.001F || ru.despitechernobyl.mc.client.scene.ClientScenePlayer.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || event.getEntity() != mc.player || mc.gameSettings.thirdPersonView != 0) {
            return;
        }
        float k = DialogCameraMath.smoothstep(blend);
        float target = Math.min(event.getFOV(), DialogCameraMath.targetFovForDistance(lastFocusDist));
        event.setFOV(event.getFOV() + (target - event.getFOV()) * k);
    }
}
