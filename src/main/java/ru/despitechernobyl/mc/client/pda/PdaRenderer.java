package ru.despitechernobyl.mc.client.pda;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует сцену ПДА (руки и ПДА) от первого лица вместо ванильной руки.
 *
 * Каждый объект один раз превращается в «display list» (готовый список команд OpenGL), дальше за кадр это одна
 * команда на объект плюс матрица позы с текущего кадра анимации.
 */
public final class PdaRenderer {

    /** Точка модели, которую мы «ставим» в позицию offset: середина задних концов рук (плечи). */
    private static final float PIVOT_X = 2.675F;
    private static final float PIVOT_Y = 1.33F;
    private static final float PIVOT_Z = 3.98F;

    private static final Map<PdaPart, Integer> LISTS = new HashMap<>();
    private static final Set<String> MIPMAPPED = new HashSet<>();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final float[] POSE = new float[16];

    public static void render(PdaModel model, double frame, Minecraft mc, ModConfig.Pda cfg) {
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null) {
            return;
        }
        mc.entityRenderer.enableLightmap();
        int light = mc.world.getCombinedLight(new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light & 65535), (float) (light >> 16));

        GlStateManager.pushMatrix();
        RenderHelper.enableStandardItemLighting();
        GlStateManager.enableLighting();
        GlStateManager.enableNormalize();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Положение сцены перед камерой (система координат глаза: вперёд это -Z, вправо +X, вверх +Y).
        GlStateManager.translate((float) cfg.offsetX, (float) cfg.offsetY, (float) cfg.offsetZ);
        GlStateManager.rotate((float) cfg.rotZ, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate((float) cfg.rotY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate((float) cfg.rotX, 1.0F, 0.0F, 0.0F);
        float s = (float) cfg.scale;
        GlStateManager.scale(s, s, s);
        GlStateManager.translate(-PIVOT_X, -PIVOT_Y, -PIVOT_Z);

        for (PdaPart part : model.parts) {
            bind(part);
            GlStateManager.pushMatrix();
            part.track.sampleMatrix(frame, POSE);
            MATRIX.clear();
            MATRIX.put(POSE);
            MATRIX.flip();
            GlStateManager.multMatrix(MATRIX);
            GlStateManager.callList(list(part));
            GlStateManager.popMatrix();
        }

        GlStateManager.enableCull();
        GlStateManager.disableNormalize();
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        mc.entityRenderer.disableLightmap();
    }

    private static void bind(PdaPart part) {
        ResourceLocation location = new ResourceLocation(Reference.MOD_ID, "textures/pda/" + part.texture + ".png");
        Minecraft.getMinecraft().getTextureManager().bindTexture(location);
        if (MIPMAPPED.add(part.texture)) {
            // Большая текстура на маленьком экране мерцала бы: включаем плавное уменьшение (mipmap).
            try {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            } catch (Throwable ignored) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            }
        }
    }

    private static int list(PdaPart part) {
        Integer id = LISTS.get(part);
        if (id != null) {
            return id;
        }
        int list = GLAllocation.generateDisplayLists(1);
        GlStateManager.glNewList(list, GL11.GL_COMPILE);
        GL11.glBegin(GL11.GL_TRIANGLES);
        for (int index : part.indices) {
            GL11.glNormal3f(part.normals[index * 3], part.normals[index * 3 + 1], part.normals[index * 3 + 2]);
            GL11.glTexCoord2f(part.uvs[index * 2], part.uvs[index * 2 + 1]);
            GL11.glVertex3f(part.positions[index * 3], part.positions[index * 3 + 1], part.positions[index * 3 + 2]);
        }
        GL11.glEnd();
        GlStateManager.glEndList();
        LISTS.put(part, list);
        return list;
    }

    private PdaRenderer() {
    }
}
