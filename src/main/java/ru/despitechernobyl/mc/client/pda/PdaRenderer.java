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
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.util.glu.Project;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует сцену ПДА (руки и ПДА) от первого лица вместо ванильной руки, глазами камеры из Blender.
 *
 * Каждый объект один раз превращается в «display list» (готовый список команд OpenGL), дальше за кадр это одна
 * команда на объект плюс матрица позы с текущего кадра анимации.
 */
public final class PdaRenderer {

    private static final Map<PdaPart, Integer> LISTS = new HashMap<>();
    private static final Set<String> MIPMAPPED = new HashSet<>();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final float[] POSE = new float[16];
    private static final FloatBuffer AMBIENT = BufferUtils.createFloatBuffer(4);
    /** GL_LIGHT_MODEL_AMBIENT. */
    private static final int LIGHT_MODEL_AMBIENT = 2899;

    private static final float[] VIEW = new float[16];

    public static void render(PdaModel model, double frame, Minecraft mc, ModConfig.Pda cfg) {
        render(model, frame, mc, model.camera, cfg.fov, cfg.shiftX, cfg.shiftY, cfg.lightAmbient);
    }

    /** Общий вариант: своя камера, поле зрения, сдвиг картинки и фоновая яркость (для тестовых сцен, например оружия). */
    public static void render(PdaModel model, double frame, Minecraft mc, RigidTrack camera, double fov, double shiftX,
                              double shiftY, double lightAmbient) {
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || camera == null) {
            return;
        }
        mc.entityRenderer.enableLightmap();
        int light = mc.world.getCombinedLight(new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ), 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light & 65535), (float) (light >> 16));

        // Собственная проекция: поле зрения камеры из Blender (а не поле зрения игрока), чтобы кадр совпал с рендером в Blender.
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate((float) shiftX, (float) shiftY, 0.0F);
        float aspect = (float) mc.displayWidth / (float) Math.max(1, mc.displayHeight);
        Project.gluPerspective((float) fov, aspect, 0.1F, 100.0F);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        // Освещение задаём при единичной матрице: источники света остаются привязаны к глазу, как у ванильной руки.
        RenderHelper.enableStandardItemLighting();
        setAmbient((float) lightAmbient);
        GlStateManager.enableLighting();
        GlStateManager.enableNormalize();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Вид: из мира сцены в систему координат камеры (положение и поворот камеры Blender на этом кадре).
        camera.sampleInverseMatrix(frame, VIEW);
        MATRIX.clear();
        MATRIX.put(VIEW);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);

        for (PdaPart part : model.parts) {
            boolean flat = part.color != null;
            if (flat) {
                GlStateManager.disableTexture2D();
                GlStateManager.color(part.color[0], part.color[1], part.color[2], 1.0F);
            } else {
                bind(part, model.textureDir);
            }
            GlStateManager.pushMatrix();
            part.track.sampleMatrix(frame, POSE);
            MATRIX.clear();
            MATRIX.put(POSE);
            MATRIX.flip();
            GlStateManager.multMatrix(MATRIX);
            GlStateManager.callList(list(part));
            GlStateManager.popMatrix();
            if (flat) {
                GlStateManager.enableTexture2D();
                GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        GlStateManager.enableCull();
        GlStateManager.disableNormalize();
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
        setAmbient(0.4F); // вернуть ванильное значение
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        mc.entityRenderer.disableLightmap();
    }

    private static void setAmbient(float a) {
        AMBIENT.clear();
        AMBIENT.put(a).put(a).put(a).put(1.0F);
        AMBIENT.flip();
        GlStateManager.glLightModel(LIGHT_MODEL_AMBIENT, AMBIENT);
    }

    /**
     * Подключает маленькую пиксельную текстуру (кожа Стива 64×64) без сглаживания: иначе пиксели размываются в кашу.
     * Режим ставится при каждом подключении: после перезагрузки ресурсов (F3+T) текстура создаётся заново со сглаживанием.
     */
    public static void bindPixel(PdaPart part, String textureDir) {
        if (part.texture.contains(":")) {
            bind(part, textureDir);
            return;
        }
        ResourceLocation location = new ResourceLocation(Reference.MOD_ID, textureDir + part.texture + ".png");
        Minecraft.getMinecraft().getTextureManager().bindTexture(location);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
    }

    /** Подключает текстуру части (другим сценам, например оружию, тоже нужна). */
    public static void bind(PdaPart part, String textureDir) {
        // Имя с двоеточием это текстура из другого мода или самого Minecraft (например, "minecraft:textures/entity/steve"):
        // она рисуется как есть, без наших настроек сглаживания.
        boolean foreign = part.texture.contains(":");
        ResourceLocation location = foreign ? new ResourceLocation(part.texture + ".png")
                : new ResourceLocation(Reference.MOD_ID, textureDir + part.texture + ".png");
        Minecraft.getMinecraft().getTextureManager().bindTexture(location);
        if (!foreign && MIPMAPPED.add(textureDir + part.texture)) {
            // Большая текстура на маленьком экране мерцала бы: включаем плавное уменьшение (mipmap).
            try {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            } catch (Throwable ignored) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            }
            applyAnisotropy();
        }
    }

    /** Анизотропная фильтрация (чётче под острым углом): уровень из настроек, но не выше возможностей видеокарты. */
    private static void applyAnisotropy() {
        try {
            if (GLContext.getCapabilities().GL_EXT_texture_filter_anisotropic) {
                float max = GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
                float want = Math.min(max, ModConfig.weapon.anisotropy);
                if (want > 1.0F) {
                    GL11.glTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, want);
                }
            }
        } catch (Throwable ignored) {
            // видеокарта не поддерживает: остаётся обычная фильтрация
        }
    }

    /** Готовый список команд OpenGL для сетки части (строится один раз). */
    public static int list(PdaPart part) {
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
