package ru.despitechernobyl.mc.client.npc;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.DialogCameraMath;

/**
 * Пост-обработка мира во время диалога: мягко размывает фон позади собеседника по буферу глубины
 * (сам NPC на переднем плане остаётся чётким) и добавляет плавное затемнение правой половины экрана под текст.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class NpcDialogBlur {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "uniform vec2 uScreen;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vUv = gl_Vertex.xy / uScreen;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform sampler2D uScene;\n"
            + "uniform sampler2D uDepth;\n"
            + "uniform vec2 uTexel;\n"
            + "uniform float uProj10;\n"
            + "uniform float uProj14;\n"
            + "uniform float uFocusDist;\n"
            + "uniform float uStrength;\n"
            + "varying vec2 vUv;\n"
            + "float linearDist(vec2 uv) {\n"
            + "    float ndc = texture2D(uDepth, uv).r * 2.0 - 1.0;\n"
            + "    float denom = ndc + uProj10;\n"
            + "    if (abs(denom) < 0.00001) return 512.0;\n"
            + "    return max(0.05, uProj14 / denom);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec3 center = texture2D(uScene, vUv).rgb;\n"
            + "    float dist = linearDist(vUv);\n"
            + "    float mask = smoothstep(uFocusDist, uFocusDist + 2.2, dist) * uStrength;\n"
            + "    vec3 col = center;\n"
            + "    if (mask > 0.01) {\n"
            + "        vec3 acc = center;\n"
            + "        float weight = 1.0;\n"
            + "        float rad = 6.5 * mask;\n"
            + "        for (int i = 0; i < 12; i++) {\n"
            + "            float ang = float(i) * 0.523599;\n"
            + "            float ring = 0.5 + 0.5 * mod(float(i), 2.0);\n"
            + "            vec2 q = clamp(vUv + vec2(cos(ang), sin(ang)) * uTexel * rad * ring, vec2(0.001), vec2(0.999));\n"
            + "            float qDist = linearDist(q);\n"
            + "            float bg = smoothstep(uFocusDist - 0.15, uFocusDist + 0.35, qDist);\n"
            + "            acc += texture2D(uScene, q).rgb * bg;\n"
            + "            weight += bg;\n"
            + "        }\n"
            + "        vec3 blurred = acc / weight;\n"
            + "        col = mix(center, blurred * 0.84, mask);\n"
            + "    }\n"
            + "    float rightShade = smoothstep(0.38, 0.72, vUv.x) * 0.52 * uStrength;\n"
            + "    float topShade = smoothstep(0.84, 0.99, vUv.y) * 0.35 * uStrength;\n"
            + "    col = mix(col, vec3(0.03, 0.035, 0.04), max(rightShade, topShade));\n"
            + "    gl_FragColor = vec4(col, 1.0);\n"
            + "}\n";

    private static final FloatBuffer PROJECTION = BufferUtils.createFloatBuffer(16);

    private static int program = -1;
    private static boolean failed;
    private static int uScreen;
    private static int uScene;
    private static int uDepth;
    private static int uTexel;
    private static int uProj10;
    private static int uProj14;
    private static int uFocusDist;
    private static int uStrength;

    private static int sceneTexture = -1;
    private static int depthTexture = -1;
    private static int texW;
    private static int texH;
    private static boolean appliedThisFrame;

    private NpcDialogBlur() {
    }

    public static boolean wasAppliedThisFrame() {
        return appliedThisFrame;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        appliedThisFrame = false;
        float blend = NpcDialogCamera.getBlend();
        if (blend <= 0.01F || !NpcDialogCamera.isDialogueOpen()) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int w = mc.displayWidth;
        int h = mc.displayHeight;
        if (w <= 0 || h <= 0 || !ensureShader()) {
            return;
        }

        PROJECTION.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, PROJECTION);
        float p10 = PROJECTION.get(10);
        float p14 = PROJECTION.get(14);

        capture(w, h);
        float strength = DialogCameraMath.smoothstep(blend);
        float focusDist = NpcDialogCamera.getFocusDistance() + 0.65F;

        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableCull();
        GlStateManager.disableBlend();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0.0, w, 0.0, h, -1.0, 1.0);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(sceneTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(depthTexture);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(program);
        GL20.glUniform2f(uScreen, w, h);
        GL20.glUniform1i(uScene, 0);
        GL20.glUniform1i(uDepth, 1);
        GL20.glUniform2f(uTexel, 1.0F / w, 1.0F / h);
        GL20.glUniform1f(uProj10, p10);
        GL20.glUniform1f(uProj14, p14);
        GL20.glUniform1f(uFocusDist, focusDist);
        GL20.glUniform1f(uStrength, strength);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buf.pos(0.0, 0.0, 0.0).endVertex();
        buf.pos(w, 0.0, 0.0).endVertex();
        buf.pos(w, h, 0.0).endVertex();
        buf.pos(0.0, h, 0.0).endVertex();
        tess.draw();
        GL20.glUseProgram(0);

        GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
        GlStateManager.bindTexture(0);
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        appliedThisFrame = true;
    }

    private static void capture(int w, int h) {
        if (sceneTexture < 0) {
            sceneTexture = GlStateManager.generateTexture();
            depthTexture = GlStateManager.generateTexture();
            texW = 0;
        }
        if (texW != w || texH != h) {
            GlStateManager.bindTexture(sceneTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            setupTexture(GL11.GL_LINEAR);

            GlStateManager.bindTexture(depthTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
            setupTexture(GL11.GL_NEAREST);
            texW = w;
            texH = h;
        }
        GlStateManager.bindTexture(sceneTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        GlStateManager.bindTexture(depthTexture);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
    }

    private static void setupTexture(int filter) {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    private static boolean ensureShader() {
        if (program >= 0) {
            return true;
        }
        if (failed) {
            return false;
        }
        ContextCapabilities caps = GLContext.getCapabilities();
        if (!caps.OpenGL20) {
            failed = true;
            LOG.warn("Dialog blur shader disabled: OpenGL 2.0 not supported");
            return false;
        }
        int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX);
        int fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
        if (vs == 0 || fs == 0) {
            failed = true;
            return false;
        }
        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, vs);
        GL20.glAttachShader(prog, fs);
        GL20.glLinkProgram(prog);
        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            LOG.warn("Dialog blur shader link failed: {}", GL20.glGetProgramInfoLog(prog, 1024));
            GL20.glDeleteProgram(prog);
            failed = true;
            return false;
        }
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        program = prog;
        uScreen = GL20.glGetUniformLocation(prog, "uScreen");
        uScene = GL20.glGetUniformLocation(prog, "uScene");
        uDepth = GL20.glGetUniformLocation(prog, "uDepth");
        uTexel = GL20.glGetUniformLocation(prog, "uTexel");
        uProj10 = GL20.glGetUniformLocation(prog, "uProj10");
        uProj14 = GL20.glGetUniformLocation(prog, "uProj14");
        uFocusDist = GL20.glGetUniformLocation(prog, "uFocusDist");
        uStrength = GL20.glGetUniformLocation(prog, "uStrength");
        return true;
    }

    private static int compile(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOG.warn("Dialog blur shader compile failed: {}", GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
