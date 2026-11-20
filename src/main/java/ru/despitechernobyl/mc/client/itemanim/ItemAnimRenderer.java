package ru.despitechernobyl.mc.client.itemanim;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;
import ru.despitechernobyl.core.itemanim.ItemAnimData;
import ru.despitechernobyl.core.itemanim.SkinnedPart;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.mc.client.pda.PdaRenderer;
import ru.despitechernobyl.mc.client.weapon.WeaponAntiAlias;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует ролик применения предмета от первого лица вместо ванильной руки, глазами камеры из Blender:
 * жёсткие части (шприц, его поршень, картридж) готовыми списками OpenGL, руки сгибаются каждый кадр ({@link SkinnedPart}),
 * прозрачные части (стеклянный картридж с жидкостью) рисуются последними. Края сглаживаются так же, как у оружия.
 */
public final class ItemAnimRenderer {

    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer AMBIENT = BufferUtils.createFloatBuffer(4);
    private static final int LIGHT_MODEL_AMBIENT = 2899;
    private static final float[] VIEW = new float[16];
    private static final float[] POSE = new float[16];
    /** Фоновая яркость (как у оружия и ПДА). */
    private static final float AMBIENT_LIGHT = 0.8F;
    private static final Map<SkinnedPart, float[][]> BUFFERS = new HashMap<>();
    private static final Map<SkinnedPart, PdaPart> TEXTURE_ONLY = new HashMap<>();

    public static void render(ItemAnimData model, double frame, Minecraft mc) {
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
        Project.gluPerspective((float) model.fovY, aspect, 0.05F, 100.0F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        RenderHelper.enableStandardItemLighting();
        setAmbient(AMBIENT_LIGHT);
        GlStateManager.enableLighting();
        GlStateManager.enableNormalize();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        model.camera.sampleInverseMatrix(0, VIEW);
        multiply(VIEW);

        String dir = ItemAnimLoader.textureDir(model.id);
        // сначала непрозрачное
        for (ItemAnimData.RigidPart part : model.rigid) {
            if (!part.blend) {
                drawRigid(part, frame, dir);
            }
        }
        for (SkinnedPart part : model.skinned) {
            if (!part.blend) {
                drawSkinned(part, frame, dir);
            }
        }
        // потом прозрачное (стекло, жидкость): смешивание по альфе, глубина не пишется
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.depthMask(false);
        for (ItemAnimData.RigidPart part : model.rigid) {
            if (part.blend) {
                drawRigid(part, frame, dir);
            }
        }
        for (SkinnedPart part : model.skinned) {
            if (part.blend) {
                drawSkinned(part, frame, dir);
            }
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();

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

    private static void drawRigid(ItemAnimData.RigidPart part, double frame, String dir) {
        PdaPart mesh = part.mesh;
        int shown = part.visibleTriangles(frame);
        if (shown <= 0) {
            return; // часть ещё не появилась (бинт до начала намотки)
        }
        boolean flat = mesh.color != null;
        if (flat) {
            GlStateManager.disableTexture2D();
            GlStateManager.color(mesh.color[0], mesh.color[1], mesh.color[2], 1.0F);
        } else if (part.pixel) {
            PdaRenderer.bindPixel(mesh, dir);
        } else {
            PdaRenderer.bind(mesh, dir);
        }
        GlStateManager.pushMatrix();
        mesh.track.sampleMatrix(frame, POSE);
        multiply(POSE);
        if (shown * 3 >= mesh.indices.length) {
            GlStateManager.callList(PdaRenderer.list(mesh));
        } else {
            // появляется по граням: треугольники уже стоят в порядке появления, рисуем первые shown штук
            GL11.glBegin(GL11.GL_TRIANGLES);
            for (int k = 0; k < shown * 3; k++) {
                int index = mesh.indices[k];
                GL11.glNormal3f(mesh.normals[index * 3], mesh.normals[index * 3 + 1], mesh.normals[index * 3 + 2]);
                GL11.glTexCoord2f(mesh.uvs[index * 2], mesh.uvs[index * 2 + 1]);
                GL11.glVertex3f(mesh.positions[index * 3], mesh.positions[index * 3 + 1], mesh.positions[index * 3 + 2]);
            }
            GL11.glEnd();
        }
        GlStateManager.popMatrix();
        if (flat) {
            GlStateManager.enableTexture2D();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private static void drawSkinned(SkinnedPart part, double frame, String dir) {
        float[][] buf = BUFFERS.get(part);
        if (buf == null) {
            buf = new float[][] {new float[part.positions.length], new float[part.normals.length]};
            BUFFERS.put(part, buf);
        }
        part.skin(part.jointMatrices(frame), buf[0], buf[1]);
        PdaPart stub = TEXTURE_ONLY.get(part);
        if (stub == null) { // только чтобы подключить текстуру тем же кодом, что у остальных частей
            stub = new PdaPart(part.name, part.texture, new float[0], new float[0], new float[0], new int[0],
                    new ru.despitechernobyl.core.pda.RigidTrack(new float[] {0, 0, 0}, new float[] {0, 0, 0, 1}, new float[] {1, 1, 1}));
            TEXTURE_ONLY.put(part, stub);
        }
        if (part.pixel) {
            PdaRenderer.bindPixel(stub, dir);
        } else {
            PdaRenderer.bind(stub, dir);
        }
        float[] p = buf[0];
        float[] n = buf[1];
        float[] uv = part.uvs;
        GL11.glBegin(GL11.GL_TRIANGLES);
        for (int index : part.indices) {
            GL11.glNormal3f(n[index * 3], n[index * 3 + 1], n[index * 3 + 2]);
            GL11.glTexCoord2f(uv[index * 2], uv[index * 2 + 1]);
            GL11.glVertex3f(p[index * 3], p[index * 3 + 1], p[index * 3 + 2]);
        }
        GL11.glEnd();
    }

    private static void multiply(float[] m) {
        MATRIX.clear();
        MATRIX.put(m);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
    }

    private static void setAmbient(float a) {
        AMBIENT.clear();
        AMBIENT.put(a).put(a).put(a).put(1.0F);
        AMBIENT.flip();
        GlStateManager.glLightModel(LIGHT_MODEL_AMBIENT, AMBIENT);
    }

    private ItemAnimRenderer() {
    }
}
