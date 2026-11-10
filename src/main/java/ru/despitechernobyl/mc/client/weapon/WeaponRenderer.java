package ru.despitechernobyl.mc.client.weapon;

import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.weapon.AttachmentSet;
import ru.despitechernobyl.core.weapon.WeaponModelData;
import ru.despitechernobyl.mc.client.pda.PdaRenderer;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует оружие с руками от первого лица вместо ванильной руки, глазами камеры из Blender (как ПДА).
 * Видимы только части основы и надетых обвесов; затвор, гильза и магазин берут свой кадр анимации.
 */
public final class WeaponRenderer {

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer AMBIENT = BufferUtils.createFloatBuffer(4);
    private static final int LIGHT_MODEL_AMBIENT = 2899;
    private static final float[] VIEW = new float[16];
    private static final float[] POSE = new float[16];

    /** Кадры для частей по каналам и дыхание. */
    public static final class Pose {
        public double main;
        public double bolt;
        public double casing;
        /** Кадр записи дыхания и насколько его показывать (0..1). */
        public double breathFrame;
        public double breathWeight;
    }

    public static void render(WeaponModelData model, AttachmentSet attachments, Pose pose, Minecraft mc, double fovOverride,
                              double ambientLight) {
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            return;
        }
        boolean smooth = WeaponAntiAlias.begin(mc, ModConfig.weapon.antialiasSamples);
        mc.entityRenderer.enableLightmap();
        int light = mc.world.getCombinedLight(new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light & 65535), (float) (light >> 16));

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        float aspect = (float) mc.displayWidth / (float) Math.max(1, mc.displayHeight);
        Project.gluPerspective((float) (fovOverride > 0 ? fovOverride : model.fovY), aspect, 0.1F, 100.0F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        RenderHelper.enableStandardItemLighting();
        setAmbient((float) ambientLight);
        GlStateManager.enableLighting();
        GlStateManager.enableNormalize();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Дыхание: небольшая поправка вида (в конце цепочки вид и поза части).
        if (model.breath != null && pose.breathWeight > 0.001) {
            model.breath.sampleMatrix(pose.breathFrame, POSE);
            blendTowardsIdentity(POSE, (float) pose.breathWeight);
            multiply(POSE);
        }
        model.camera.sampleInverseMatrix(0, VIEW);
        multiply(VIEW);

        String textureDir = WeaponModelLoader.textureDir(model.id);
        for (WeaponModelData.Part part : model.parts) {
            if (!attachments.isGroupVisible(part.group)) {
                continue;
            }
            PdaPart mesh = part.mesh;
            boolean flat = mesh.color != null;
            if (part.additive) {
                GlStateManager.disableLighting();
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                GlStateManager.depthMask(false);
            }
            if (flat) {
                GlStateManager.disableTexture2D();
                GlStateManager.color(mesh.color[0], mesh.color[1], mesh.color[2], 1.0F);
            } else {
                PdaRenderer.bind(mesh, textureDir);
            }
            GlStateManager.pushMatrix();
            if (part.rel) {
                model.root.sampleMatrix(pose.main, POSE);
                multiply(POSE);
            }
            double frame = part.rel ? WeaponModelData.channelFrame(part.channel, pose.main, pose.bolt, pose.casing) : pose.main;
            mesh.track.sampleMatrix(frame, POSE);
            multiply(POSE);
            GlStateManager.callList(PdaRenderer.list(mesh));
            GlStateManager.popMatrix();
            if (flat) {
                GlStateManager.enableTexture2D();
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            }
            if (part.additive) {
                GlStateManager.depthMask(true);
                GlStateManager.disableBlend();
                GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GlStateManager.enableLighting();
            }
        }

        GlStateManager.enableCull();
        GlStateManager.disableNormalize();
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
        setAmbient(0.4F);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        mc.entityRenderer.disableLightmap();
        if (smooth) {
            WeaponAntiAlias.end(mc);
        }
    }

    private static void multiply(float[] m) {
        MATRIX.clear();
        MATRIX.put(m);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
    }

    /** Смешивает матрицу с единичной: weight 1 это как есть, 0 это без поправки. Для малых поправок дыхания хватает линейного смешивания. */
    private static void blendTowardsIdentity(float[] m, float weight) {
        for (int i = 0; i < 16; i++) {
            float identity = (i % 5 == 0) ? 1.0F : 0.0F;
            m[i] = identity + (m[i] - identity) * weight;
        }
    }

    private static void setAmbient(float a) {
        AMBIENT.clear();
        AMBIENT.put(a).put(a).put(a).put(1.0F);
        AMBIENT.flip();
        GlStateManager.glLightModel(LIGHT_MODEL_AMBIENT, AMBIENT);
    }

    private WeaponRenderer() {
    }
}
