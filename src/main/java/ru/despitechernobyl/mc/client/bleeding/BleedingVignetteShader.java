package ru.despitechernobyl.mc.client.bleeding;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GLContext;
import ru.despitechernobyl.Reference;

/**
 * GLSL-шейдер красной пульсирующей виньетки при кровотечении.
 * Центр экрана остаётся абсолютно чистым, по краям мягкое алое затемнение с плавным органичным пульсом.
 * При отсутствии GLSL 1.20 аккуратно не падает (один раз пишет в лог).
 */
@SideOnly(Side.CLIENT)
final class BleedingVignetteShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vUv = gl_MultiTexCoord0.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform float uIntensity;\n"
            + "uniform float uPulse;\n"
            + "uniform float uTime;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vec2 p = (vUv - vec2(0.5)) * vec2(2.0, 2.0);\n"
            + "    // мягкий эллипс с чуть более выраженными углами\n"
            + "    float r = length(p * vec2(0.92, 1.05));\n"
            + "    float inner = mix(0.62, 0.44, uIntensity);\n"
            + "    float outer = 1.38;\n"
            + "    float vig = smoothstep(inner, outer, r);\n"
            + "    // лёгкая живая неоднородность по контуру\n"
            + "    float angle = atan(p.y, p.x);\n"
            + "    float wave = 0.94 + 0.06 * sin(angle * 3.0 + uTime * 0.9);\n"
            + "    float alpha = clamp(vig * vig * uIntensity * (0.72 + 0.28 * uPulse) * wave, 0.0, 0.72);\n"
            + "    // глубокий тёмно-алый у самого края и чуть светлее к середине виньетки\n"
            + "    vec3 edgeCol = vec3(0.52, 0.04, 0.05);\n"
            + "    vec3 midCol  = vec3(0.76, 0.10, 0.11);\n"
            + "    vec3 col = mix(midCol, edgeCol, smoothstep(0.65, 1.35, r));\n"
            + "    gl_FragColor = vec4(col, alpha);\n"
            + "}\n";

    private static boolean initialized;
    private static int program;
    private static int uIntensity = -1;
    private static int uPulse = -1;
    private static int uTime = -1;

    private BleedingVignetteShader() {
    }

    private static boolean ensureCompiled() {
        if (initialized) {
            return program != 0;
        }
        initialized = true;
        try {
            ContextCapabilities caps = GLContext.getCapabilities();
            if (!caps.OpenGL20) {
                LOG.warn("BleedingVignetteShader: OpenGL 2.0 unavailable, vignette shader disabled.");
                return false;
            }
            int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX);
            int fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
            if (vs == 0 || fs == 0) {
                if (vs != 0) GL20.glDeleteShader(vs);
                if (fs != 0) GL20.glDeleteShader(fs);
                return false;
            }
            int prog = GL20.glCreateProgram();
            GL20.glAttachShader(prog, vs);
            GL20.glAttachShader(prog, fs);
            GL20.glLinkProgram(prog);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                LOG.warn("BleedingVignetteShader link failed: {}", GL20.glGetProgramInfoLog(prog, 1024));
                GL20.glDeleteProgram(prog);
                return false;
            }
            program = prog;
            uIntensity = GL20.glGetUniformLocation(prog, "uIntensity");
            uPulse = GL20.glGetUniformLocation(prog, "uPulse");
            uTime = GL20.glGetUniformLocation(prog, "uTime");
            return true;
        } catch (Throwable t) {
            LOG.warn("BleedingVignetteShader init failed: {}", t.toString());
            return false;
        }
    }

    private static int compile(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOG.warn("BleedingVignetteShader compile failed: {}", GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }

    /** Рисует полноэкранную красную пульсирующую виньетку в текущих координатах ScaledResolution. */
    static void draw(int width, int height, float intensity, float pulse, float timeSec) {
        if (intensity <= 0.002F || !ensureCompiled()) {
            return;
        }
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        GL20.glUseProgram(program);
        if (uIntensity >= 0) GL20.glUniform1f(uIntensity, intensity);
        if (uPulse >= 0) GL20.glUniform1f(uPulse, pulse);
        if (uTime >= 0) GL20.glUniform1f(uTime, timeSec);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        buf.pos(0.0, height, 0.0).tex(0.0, 1.0).endVertex();
        buf.pos(width, height, 0.0).tex(1.0, 1.0).endVertex();
        buf.pos(width, 0.0, 0.0).tex(1.0, 0.0).endVertex();
        buf.pos(0.0, 0.0, 0.0).tex(0.0, 0.0).endVertex();
        tess.draw();

        GL20.glUseProgram(0);
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
    }
}
