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
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.util.glu.Project;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaClipId;
import ru.despitechernobyl.core.pda.PdaInertia;
import ru.despitechernobyl.core.pda.PdaInterference;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.PdaScreenMath;
import ru.despitechernobyl.core.pda.RigidTrack;
import ru.despitechernobyl.mc.client.emission.ClientEmissionState;
import ru.despitechernobyl.mc.client.psi.ClientPsiState;
import ru.despitechernobyl.mc.client.radiation.ClientRadiationState;
import ru.despitechernobyl.mc.client.weapon.WeaponAntiAlias;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует 3D-сцену ПДА (руки, корпус, 6 анимированных кнопок и живой 3D-экран FBO) от первого лица,
 * а также старый одно-клиповый формат {@link PdaModel} (используется в тестовых сценах).
 */
public final class PdaRenderer {

    private static final Map<PdaPart, Integer> LISTS = new HashMap<>();
    private static final Set<String> MIPMAPPED = new HashSet<>();
    private static final Map<PdaV2Model.SkinnedMesh, float[][]> SKIN_BUFFERS = new HashMap<>();
    private static final Map<PdaV2Model.SkinnedMesh, PdaPart> SKIN_TEX_STUBS = new HashMap<>();
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final float[] POSE = new float[16];
    private static final float[] POSE_PREV = new float[16];
    private static final float[] ZOOM_MAT = new float[16];
    private static final float[] INERTIA_MAT = new float[16];
    private static final float[] ROOT_MAT = new float[16];
    private static final float[] SCREEN_CAM_MAT = new float[16];
    private static final FloatBuffer AMBIENT = BufferUtils.createFloatBuffer(4);
    /** GL_LIGHT_MODEL_AMBIENT. */
    private static final int LIGHT_MODEL_AMBIENT = 2899;

    private static final float[] VIEW = new float[16];

    /** Радиус обнаружения враждебных мобов для красного/зелёного индикатора на корпусе ПДА (метры/блоки). */
    private static final double HOSTILE_SCAN_RADIUS = 30.0;
    private static long lastHostileScanMs;
    private static boolean cachedHostileNearby;

    /** Проверяет наличие живого враждебного моба (IMob) в радиусе 30 блоков (кэш 150 мс). */
    private static boolean isHostileNearby(Minecraft mc, EntityPlayerSP player) {
        long now = System.currentTimeMillis();
        if (now - lastHostileScanMs < 150L) {
            return cachedHostileNearby;
        }
        lastHostileScanMs = now;
        AxisAlignedBB box = player.getEntityBoundingBox().grow(HOSTILE_SCAN_RADIUS);
        double maxSq = HOSTILE_SCAN_RADIUS * HOSTILE_SCAN_RADIUS;
        boolean found = false;
        for (EntityLivingBase e : mc.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (e instanceof IMob && e.isEntityAlive() && !e.isDead && player.getDistanceSq(e) <= maxSq) {
                found = true;
                break;
            }
        }
        cachedHostileNearby = found;
        return found;
    }

    /** Кэш последнего отрисованного положения 3D-экрана (для точного 3D-рейкаста курсора мыши). */
    private static final float[] LAST_SCREEN_CORNERS = new float[12];
    private static boolean hasScreenCorners;
    private static double lastFovY = ModConfig.Pda.DEFAULT_FOV;
    private static double lastAspect = 16.0 / 9.0;
    private static double lastShiftX;
    private static double lastShiftY;

    /**
     * Рейкаст курсора мыши в последний отрисованный 3D-экран ПДА.
     *
     * @param ndcX -1..+1 (слева направо)
     * @param ndcY -1..+1 (снизу вверх)
     */
    public static PdaScreenMath.Hit raycastScreen(double ndcX, double ndcY) {
        if (!hasScreenCorners) {
            return PdaScreenMath.MISS;
        }
        return PdaScreenMath.raycast(ndcX, ndcY, lastFovY, lastAspect, lastShiftX, lastShiftY, LAST_SCREEN_CORNERS);
    }

    public static void clearScreenCorners() {
        hasScreenCorners = false;
    }

    /**
     * Рисует многоклиповую 60 FPS модель ПДА с живым 3D-экраном из FBO, инерцией и приближением к глазам.
     */
    public static void renderV2(PdaV2Model model, PdaClipId clipId, double frame,
                                PdaClipId prevClipId, double prevFrame, double crossFadeWeight,
                                double zoomBlend, double screenPower, PdaInertia inertia,
                                int screenTexId, Minecraft mc, ModConfig.Pda cfg) {
        EntityPlayerSP player = mc.player;
        if (player == null || mc.world == null || model == null) {
            hasScreenCorners = false;
            return;
        }
        PdaV2Model.ClipData clip = model.clip(clipId);
        if (clip == null) {
            hasScreenCorners = false;
            return;
        }
        boolean blending = prevClipId != null && crossFadeWeight < 0.999 && model.clip(prevClipId) != null;
        PdaV2Model.ClipData prevClip = blending ? model.clip(prevClipId) : null;
        float blendT = (float) crossFadeWeight;

        boolean smooth = WeaponAntiAlias.begin(mc, ModConfig.weapon.antialiasSamples);

        mc.entityRenderer.enableLightmap();
        BlockPos eyePos = new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        int light = mc.world.getCombinedLight(eyePos, 0);
        int blockL = (light & 0xFFFF) >> 4;
        int skyL = (light >> 20) & 0xF;
        float sunBright = mc.world.getSunBrightness(1.0F);
        float worldLight = Math.min(1.0F, Math.max(blockL / 15.0F, (skyL / 15.0F) * sunBright));
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, (float) (light & 65535), (float) (light >> 16));

        double activeFov = cfg.fov + (cfg.zoomFov - cfg.fov) * zoomBlend;
        float aspect = (float) mc.displayWidth / (float) Math.max(1, mc.displayHeight);
        lastFovY = activeFov;
        lastAspect = aspect;
        lastShiftX = cfg.shiftX;
        lastShiftY = cfg.shiftY;

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.translate((float) cfg.shiftX, (float) cfg.shiftY, 0.0F);
        Project.gluPerspective((float) activeFov, aspect, 0.04F, 100.0F);

        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        // Освещение привязано к камере, как у ванильной руки, но учитывает реальную темноту ночи
        RenderHelper.enableStandardItemLighting();
        float nightScaledAmbient = (float) (cfg.lightAmbient * (0.12 + 0.88 * worldLight));
        setAmbient(nightScaledAmbient);
        GlStateManager.enableLighting();
        GlStateManager.enableNormalize();
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Собираем корневую матрицу в camera-space: плавный переход (положение в руках -> по центру в зуме) * инерция
        float rootX = (float) (cfg.handShiftX + (cfg.zoomShiftX - cfg.handShiftX) * zoomBlend);
        float rootY = (float) (cfg.handShiftY + (cfg.zoomShiftY - cfg.handShiftY) * zoomBlend);
        float rootZ = (float) (cfg.handPull + (cfg.zoomPull - cfg.handPull) * zoomBlend);
        setTranslationMatrix(rootX, rootY, rootZ, ZOOM_MAT);
        if (inertia != null && cfg.inertia > 0.001) {
            inertia.writeMatrix(zoomBlend, cfg.inertia, INERTIA_MAT);
            PdaScreenMath.mulMat4(ZOOM_MAT, INERTIA_MAT, ROOT_MAT);
        } else {
            System.arraycopy(ZOOM_MAT, 0, ROOT_MAT, 0, 16);
        }
        multiplyMatrix(ROOT_MAT);

        // 1. Жёсткие части (корпус ПДА + 6 физических кнопок через быстрые display list + normal-map шейдер + LED)
        boolean hostileNearby = isHostileNearby(mc, player);
        boolean bodyShaderOn = false;
        for (int i = 0; i < model.rigidParts.size(); i++) {
            PdaV2Model.RigidMesh rp = model.rigidParts.get(i);
            if (rp.pixel) {
                if (bodyShaderOn) {
                    PdaShaders.end();
                    bodyShaderOn = false;
                }
                bindPixel(rp.mesh, model.textureDir);
            } else {
                bind(rp.mesh, model.textureDir);
                if (!bodyShaderOn) {
                    bodyShaderOn = PdaShaders.beginBody((float) cfg.lightAmbient, worldLight, (float) screenPower, hostileNearby);
                }
            }
            sampleBlended(clip.rigidTracks[i], frame, blending ? prevClip.rigidTracks[i] : null, prevFrame, blendT, POSE);
            GlStateManager.pushMatrix();
            multiplyMatrix(POSE);
            GlStateManager.callList(list(rp.mesh));
            GlStateManager.popMatrix();
        }
        if (bodyShaderOn) {
            PdaShaders.end();
        }

        // 2. Скиновые части (руки Стива со сгибом в локтях)
        for (int i = 0; i < model.skinnedParts.size(); i++) {
            PdaV2Model.SkinnedMesh sp = model.skinnedParts.get(i);
            RigidTrack[] tracks = clip.skinnedJointTracks[i];
            RigidTrack[] prevTracks = blending ? prevClip.skinnedJointTracks[i] : null;
            float[][] jointMats = new float[sp.jointCount][16];
            for (int j = 0; j < sp.jointCount; j++) {
                sampleBlended(tracks[j], frame, prevTracks != null ? prevTracks[j] : null, prevFrame, blendT, jointMats[j]);
            }
            drawSkinnedV2(sp, jointMats, model.textureDir);
        }

        // 3. Живой 3D-экран ПДА (fullbright + шейдер стекла, ЖК-матрицы и радиопомех Зоны)
        sampleBlended(clip.screenTrack, frame, blending ? prevClip.screenTrack : null, prevFrame, blendT, POSE);
        PdaScreenMath.mulMat4(ROOT_MAT, POSE, SCREEN_CAM_MAT);
        PdaScreenMath.transformCorners(SCREEN_CAM_MAT, model.screen.corners, LAST_SCREEN_CORNERS);
        hasScreenCorners = true;

        ru.despitechernobyl.core.emission.EmissionPhase emPhase = ClientEmissionState.getPhase();
        PdaInterference.State interference = PdaInterference.compute(
                screenPower,
                ClientPsiState.getDose(),
                ClientRadiationState.getDose(),
                emPhase == ru.despitechernobyl.core.emission.EmissionPhase.WAVE,
                emPhase == ru.despitechernobyl.core.emission.EmissionPhase.WARNING_2);
        drawScreenQuad(model.screen, POSE, screenTexId, (float) screenPower, (float) zoomBlend, worldLight, interference);

        // Восстанавливаем состояние OpenGL
        GlStateManager.enableCull();
        GlStateManager.disableNormalize();
        GlStateManager.disableLighting();
        RenderHelper.disableStandardItemLighting();
        setAmbient(0.4F);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        mc.entityRenderer.disableLightmap();

        if (smooth) {
            WeaponAntiAlias.end(mc);
        }
    }

    private static void drawScreenQuad(PdaV2Model.ScreenMesh screen, float[] pose, int screenTexId,
                                       float power, float zoomBlend, float worldLight,
                                       PdaInterference.State interference) {
        GlStateManager.pushMatrix();
        multiplyMatrix(pose);
        GlStateManager.disableLighting();
        // Полная яркость, чтобы экран ПДА читался даже ночью в подземельях
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);

        boolean shaderOn = false;
        if (screenTexId > 0 && power > 0.01F) {
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(screenTexId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            // Во время активного глитча отключаем мипмапы экрана, чтобы резкие сдвиги UV на границах полос
            // не вызывали скачка производной dFdy и размазанных/рваных швов на видеокарте.
            boolean glitchActive = interference != null && interference.glitch > 0.01F;
            if (glitchActive) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            } else {
                try {
                    GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                    GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.5F);
                } catch (Throwable ignored) {
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                }
                applyAnisotropy();
            }
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GlStateManager.color(power, power, power, 1.0F);
            shaderOn = PdaShaders.beginScreen(power, zoomBlend, worldLight, interference);
        } else {
            GlStateManager.disableTexture2D();
            GlStateManager.color(0.05F, 0.06F, 0.06F, 1.0F);
        }

        GL11.glBegin(GL11.GL_TRIANGLES);
        for (int index : screen.indices) {
            GL11.glNormal3f(screen.normals[index * 3], screen.normals[index * 3 + 1], screen.normals[index * 3 + 2]);
            GL11.glTexCoord2f(screen.uvs[index * 2], screen.uvs[index * 2 + 1]);
            GL11.glVertex3f(screen.positions[index * 3], screen.positions[index * 3 + 1], screen.positions[index * 3 + 2]);
        }
        GL11.glEnd();

        if (shaderOn) {
            PdaShaders.end();
        }
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static void drawSkinnedV2(PdaV2Model.SkinnedMesh part, float[][] jointMats, String dir) {
        float[][] buf = SKIN_BUFFERS.get(part);
        if (buf == null) {
            buf = new float[][] {new float[part.positions.length], new float[part.normals.length]};
            SKIN_BUFFERS.put(part, buf);
        }
        part.skin(jointMats, buf[0], buf[1]);
        PdaPart stub = SKIN_TEX_STUBS.get(part);
        if (stub == null) {
            stub = new PdaPart(part.name, part.texture, new float[0], new float[0], new float[0], new int[0],
                    new RigidTrack(new float[] {0, 0, 0}, new float[] {0, 0, 0, 1}, new float[] {1, 1, 1}));
            SKIN_TEX_STUBS.put(part, stub);
        }
        if (part.pixel) {
            bindPixel(stub, dir);
        } else {
            bind(stub, dir);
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

    private static void sampleBlended(RigidTrack curr, double frame, RigidTrack prev, double prevFrame,
                                      float weight, float[] out) {
        curr.sampleMatrix(frame, out);
        if (prev != null && weight < 0.999F) {
            prev.sampleMatrix(prevFrame, POSE_PREV);
            PdaScreenMath.lerpMat4(POSE_PREV, out, weight, out);
        }
    }

    private static void setTranslationMatrix(float tx, float ty, float tz, float[] out) {
        for (int i = 0; i < 16; i++) {
            out[i] = 0.0F;
        }
        out[0] = 1.0F;
        out[5] = 1.0F;
        out[10] = 1.0F;
        out[15] = 1.0F;
        out[12] = tx;
        out[13] = ty;
        out[14] = tz;
    }

    private static void multiplyMatrix(float[] m) {
        MATRIX.clear();
        MATRIX.put(m);
        MATRIX.flip();
        GlStateManager.multMatrix(MATRIX);
    }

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
        BlockPos eyePos = new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        int light = mc.world.getCombinedLight(eyePos, 0);
        int blockL = (light & 0xFFFF) >> 4;
        int skyL = (light >> 20) & 0xF;
        float sunBright = mc.world.getSunBrightness(1.0F);
        float worldLight = Math.min(1.0F, Math.max(blockL / 15.0F, (skyL / 15.0F) * sunBright));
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
                GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.75F);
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
