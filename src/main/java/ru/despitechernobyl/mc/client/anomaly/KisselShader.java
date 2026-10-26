package ru.despitechernobyl.mc.client.anomaly;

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
 * Шейдер лужи «Киселя»: рисует всю лужу одним квадратом на земле, без текстур (всё считается по формулам, поэтому нет повторов и швов).
 * <ul>
 * <li><b>Край:</b> неровный, медленно «дышит» (шум по направлению, периодический, без шва); у края светлый валик, как у капли геля.</li>
 * <li><b>Жилки:</b> тонкие светящиеся прожилки (шум «гребней» в двух масштабах с искажением и медленным дрейфом), по ним бежит пульсация.</li>
 * <li><b>Пузыри:</b> {@link ru.despitechernobyl.core.anomaly.KisselLook#bubble}: вспухают, держат блик и лопаются со вспышкой и кольцом.</li>
 * <li><b>Свечение:</b> за краем мягкое сияние на землю (без затемнения мира).</li>
 * </ul>
 * Выход с предумноженной прозрачностью (смешивание ONE, ONE_MINUS_SRC_ALPHA): тело лужи плотное и видно днём, свечение только добавляет света.
 * Если видеокарта не умеет шейдеры, лужи не видно (один раз пишем причину в лог).
 */
@SideOnly(Side.CLIENT)
final class KisselShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec2 vP;\n"
            + "void main() {\n"
            + "    vP = gl_MultiTexCoord0.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform float uTime;\n"
            + "uniform float uRadius;\n"
            + "uniform float uSeed;\n"
            + "uniform float uGlow;\n"
            + "uniform float uStir;\n"
            + "uniform float uAlpha;\n"
            + "uniform vec3 uColor;\n"
            + "uniform vec3 uBase;\n"
            + "uniform vec4 uBub[9];\n"
            + "varying vec2 vP;\n"
            + "float hash(vec2 p) {\n"
            + "    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);\n"
            + "}\n"
            + "float noise(vec2 p) {\n"
            + "    vec2 i = floor(p);\n"
            + "    vec2 f = fract(p);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);\n"
            + "}\n"
            + "float ridge(vec2 p) {\n"
            + "    return 1.0 - abs(noise(p) * 2.0 - 1.0);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 p = vP / uRadius;\n"
            + "    float r = length(p);\n"
            + "    if (r > 1.6) discard;\n"
            + "    float t = uTime;\n"
            + "    vec2 dir = p / max(r, 0.0001);\n"
            + "    // край: неровный и медленно дышащий (шум по направлению, поэтому без шва на повороте угла)\n"
            + "    float e = 0.86 + 0.09 * (noise(dir * 1.7 + vec2(uSeed, t * 0.11)) - 0.5) * 2.0\n"
            + "            + 0.045 * (noise(dir * 4.3 + vec2(t * 0.19, uSeed * 1.7)) - 0.5) * 2.0\n"
            + "            + 0.012 * sin(t * 1.3 + uSeed + dot(dir, vec2(3.0, 1.0)) * 5.0);\n"
            + "    float body = 1.0 - smoothstep(e - 0.045, e, r);\n"
            + "    vec3 add = vec3(0.0);\n"
            + "    float a = 0.0;\n"
            + "    // сияние за краем (на землю вокруг)\n"
            + "    float halo = exp(-max(r - e, 0.0) * 4.2) * (1.0 - smoothstep(1.1, 1.6, r)) * (1.0 - body);\n"
            + "    add += uColor * halo * 0.30 * uGlow;\n"
            + "    if (body > 0.001) {\n"
            + "        // жилки: гребни шума в двух масштабах, искажённые медленно текущим шумом\n"
            + "        vec2 w = p * 3.0 + uSeed * 3.1;\n"
            + "        w += 0.65 * vec2(noise(p * 2.1 + vec2(t * 0.13, 0.0)), noise(p * 2.1 + vec2(7.7, -t * 0.11))) ;\n"
            + "        float v1 = pow(ridge(w + vec2(t * 0.05, 0.0)), 5.0);\n"
            + "        float v2 = pow(ridge(w * 2.3 + vec2(3.3, -t * 0.07)), 6.0);\n"
            + "        float v3 = pow(ridge(w * 4.1 + vec2(-t * 0.09, 8.1)), 7.0);\n"
            + "        float veins = clamp(max(v1, max(v2 * 0.8, v3 * 0.55)), 0.0, 1.0);\n"
            + "        // по жилкам бежит пульсация\n"
            + "        float wave = 0.72 + 0.28 * sin(r * 6.5 - t * 1.6 + noise(p * 3.0 + uSeed) * 4.0);\n"
            + "        float lump = 0.35 + 0.65 * noise(p * 2.4 + vec2(uSeed, t * 0.1));\n"
            + "        float rim = smoothstep(e - 0.22, e - 0.02, r);\n"
            + "        float core = 1.0 - smoothstep(0.0, e, r);\n"
            + "        float glowK = uGlow * (1.0 + 0.2 * uStir);\n"
            + "        vec3 dark = uBase * (0.55 + 0.6 * lump);\n"
            + "        vec3 lit = uColor * (0.14 + 0.28 * lump * core + 0.55 * veins * wave + 0.38 * rim) * glowK;\n"
            + "        vec3 body_col = dark + lit + uColor * veins * veins * 0.25 * glowK;\n"
            + "        add += body_col * body;\n"
            + "        a = body * 0.94;\n"
            + "    }\n"
            + "    // пузыри\n"
            + "    for (int i = 0; i < 9; i++) {\n"
            + "        vec4 b = uBub[i];\n"
            + "        if (b.z > 0.002) {\n"
            + "            vec2 d = (p - b.xy) / b.z;\n"
            + "            float rr = length(d);\n"
            + "            if (rr < 2.6) {\n"
            + "                float disc = 1.0 - smoothstep(0.92, 1.0, rr);\n"
            + "                float ring = smoothstep(0.62, 0.93, rr) * (1.0 - smoothstep(0.93, 1.0, rr));\n"
            + "                float hi = 1.0 - smoothstep(0.0, 0.34, length(d - vec2(-0.38, -0.42)));\n"
            + "                float dome = (1.0 - rr * rr) * disc;\n"
            + "                vec3 bc = mix(uColor, vec3(1.0), 0.55);\n"
            + "                vec3 c = uBase * 0.2 * dome + uColor * (0.22 * dome + 0.9 * ring) * uGlow + bc * hi * 0.95 * disc;\n"
            + "                float ba = disc * (0.35 + 0.55 * ring) + hi * 0.5 * disc;\n"
            + "                // вспышка и кольцо брызг при лопании\n"
            + "                float flash = b.w * exp(-rr * rr * 1.1);\n"
            + "                float splash = b.w * exp(-pow((rr - (1.15 + 0.9 * b.w)) * 3.2, 2.0)) * 0.7;\n"
            + "                c += bc * (flash * 0.8 + splash) * uGlow;\n"
            + "                ba = max(ba, min(1.0, flash * 0.5 + splash * 0.6));\n"
            + "                add = add * (1.0 - ba * 0.55) + c;\n"
            + "                a = max(a, min(1.0, ba));\n"
            + "            }\n"
            + "        }\n"
            + "    }\n"
            + "    gl_FragColor = vec4(add * uAlpha, a * uAlpha);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uTime;
    static int uRadius;
    static int uSeed;
    static int uGlow;
    static int uStir;
    static int uAlpha;
    static int uColor;
    static int uBase;
    static int uBub;

    private KisselShader() {
    }

    /** Шейдер готов к работе (собирается при первом вызове). */
    static boolean ready() {
        if (failed) {
            return false;
        }
        if (program >= 0) {
            return true;
        }
        try {
            ContextCapabilities caps = GLContext.getCapabilities();
            if (!caps.OpenGL20) {
                throw new IllegalStateException("OpenGL 2.0 is not supported");
            }
            int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX);
            int fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT);
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, vs);
            GL20.glAttachShader(p, fs);
            GL20.glLinkProgram(p);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IllegalStateException("link: " + GL20.glGetProgramInfoLog(p, 4096));
            }
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            uTime = GL20.glGetUniformLocation(p, "uTime");
            uRadius = GL20.glGetUniformLocation(p, "uRadius");
            uSeed = GL20.glGetUniformLocation(p, "uSeed");
            uGlow = GL20.glGetUniformLocation(p, "uGlow");
            uStir = GL20.glGetUniformLocation(p, "uStir");
            uAlpha = GL20.glGetUniformLocation(p, "uAlpha");
            uColor = GL20.glGetUniformLocation(p, "uColor");
            uBase = GL20.glGetUniformLocation(p, "uBase");
            uBub = GL20.glGetUniformLocation(p, "uBub");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Kissel shader is disabled: {}", e.toString());
            return false;
        }
    }

    static int program() {
        return program;
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("compile: " + GL20.glGetShaderInfoLog(shader, 4096));
        }
        return shader;
    }
}
