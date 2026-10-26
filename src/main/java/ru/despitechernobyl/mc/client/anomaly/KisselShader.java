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
 * Шейдер лужи «Киселя»: рисует всю плёнку одним квадратом на земле, без текстур (всё считается по формулам, поэтому нет повторов и швов).
 * Вид снят с видео-референса автора (S.T.A.L.K.E.R. 2): матовая серно-жёлтая плёнка с рваными пятнами разной толщины.
 * <ul>
 * <li><b>Пятна:</b> «толщина» плёнки это шум в пять слоёв, искажённый другим шумом; слои медленно сползают в разные стороны, поэтому рисунок
 * лениво «кипит». Толстые места яркие и плотные, тонкие тёмные и полупрозрачные (сквозь них видна земля), как проплешины на референсе.</li>
 * <li><b>Край:</b> рваный, с островками: чем дальше от центра, тем больше проплешин, у самого края плёнка рассыпается пятнами.</li>
 * <li><b>Зерно:</b> мелкая зернистость, чтобы плёнка не выглядела гладкой пластмассой. Блеска и белых бликов нет.</li>
 * <li><b>Пузыри:</b> {@link ru.despitechernobyl.core.anomaly.KisselLook#bubble}: мелкие вздутия с бликом и тенью, после лопания слабое кольцо ряби.
 * Видны только там, где плёнка толстая.</li>
 * </ul>
 * Выход с предумноженной прозрачностью (смешивание ONE, ONE_MINUS_SRC_ALPHA). Тёмные места почти не светятся, яркие около 65% яркости, поэтому
 * днём это матовое пятно, а ночью оно заметно, но не слепит. Если видеокарта не умеет шейдеры, лужи не видно (один раз пишем причину в лог).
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
            + "uniform float uFlow;\n"
            + "uniform float uRadius;\n"
            + "uniform float uSeed;\n"
            + "uniform float uGlow;\n"
            + "uniform float uAlpha;\n"
            + "uniform vec3 uBright;\n"
            + "uniform vec3 uMid;\n"
            + "uniform vec3 uDark;\n"
            + "uniform vec4 uBubA[12];\n"
            + "uniform vec4 uBubB[12];\n"
            + "varying vec2 vP;\n"
            + "float hash(vec2 p) {\n"
            + "    vec3 p3 = fract(vec3(p.xyx) * 0.1031);\n"
            + "    p3 += dot(p3, p3.yzx + 33.33);\n"
            + "    return fract((p3.x + p3.y) * p3.z);\n"
            + "}\n"
            + "float noise(vec2 p) {\n"
            + "    vec2 i = floor(p);\n"
            + "    vec2 f = fract(p);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);\n"
            + "}\n"
            + "float fbm(vec2 p, float t) {\n"
            + "    float s = 0.0;\n"
            + "    float a = 0.5;\n"
            + "    for (int i = 0; i < 5; i++) {\n"
            + "        float fi = float(i);\n"
            + "        vec2 drift = vec2(cos(fi * 2.1 + uSeed), sin(fi * 1.7 + uSeed * 0.7)) * (0.035 + 0.02 * fi) * t;\n"
            + "        s += a * noise(p + drift);\n"
            + "        p = p * 2.03 + vec2(17.1, 9.3);\n"
            + "        a *= 0.5;\n"
            + "    }\n"
            + "    return s / 0.96875;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec2 p = vP / uRadius;\n"
            + "    float r = length(p);\n"
            + "    if (r > 1.4) discard;\n"
            + "    vec2 dir = p / max(r, 0.0001);\n"
            + "    // толщина плёнки: искажённый шум, слои течут в разные стороны\n"
            + "    vec2 q = vP * 1.2 + vec2(uSeed * 1.3, uSeed * 0.7);\n"
            + "    vec2 w = vec2(fbm(q * 0.55 + 3.7, uFlow * 0.8), fbm(q * 0.55 - 8.1, uFlow * 0.7));\n"
            + "    vec2 qw = q + (w - 0.5) * 1.0;\n"
            + "    float n = fbm(qw, uFlow);\n"
            + "    float n2 = fbm(qw * 2.6 + 11.0, uFlow * 1.4);\n"
            + "    float f = n * 0.8 + n2 * 0.2;\n"
            + "    // рваный край: проплешин больше к краю, плёнка рассыпается островками\n"
            + "    float rim = (noise(dir * 2.4 + vec2(uSeed, uTime * 0.05)) - 0.5) * 0.20\n"
            + "              + (noise(dir * 6.5 - vec2(uSeed, uTime * 0.07)) - 0.5) * 0.06;\n"
            + "    float bias = 0.12 - 0.26 * smoothstep(0.45, 1.05, r + rim);\n"
            + "    // плавный переход от тёмного к яркому (как на референсе много средних тонов, а не только «яркое» и «тёмное»)\n"
            + "    float th = smoothstep(0.30, 0.72, f + bias);\n"
            + "    th *= 0.8 + 0.4 * noise(vP * 9.0 + uSeed);\n"
            + "    th = clamp(th, 0.0, 1.0);\n"
            + "    float edgeMask = 1.0 - smoothstep(0.90, 1.18, r + rim * 1.3);\n"
            + "    // цвет: тёмная грязь, средний, яркий жёлтый на самых толстых местах\n"
            + "    vec3 col = th < 0.5 ? mix(uDark, uMid, th * 2.0) : mix(uMid, uBright, (th - 0.5) * 2.0);\n"
            + "    float grain = 0.6 * noise(vP * 37.0 + uSeed * 3.0) + 0.4 * noise(vP * 83.0 - uSeed);\n"
            + "    col *= (0.90 + 0.20 * grain) * uGlow;\n"
            + "    float a = edgeMask * (0.10 + 0.86 * smoothstep(0.05, 0.60, th));\n"
            + "    vec3 add = col * a;\n"
            + "    // пузыри: мелкие вздутия плёнки и кольца ряби\n"
            + "    float filmHere = smoothstep(0.35, 0.75, th) * edgeMask;\n"
            + "    float block = 1.0 / uRadius;\n"
            + "    for (int i = 0; i < 12; i++) {\n"
            + "        vec4 A = uBubA[i];\n"
            + "        vec2 d = p - A.xy;\n"
            + "        float dl = length(d);\n"
            + "        if (A.z > 0.0004 && dl < A.z * 1.3) {\n"
            + "            vec2 e = d / A.z;\n"
            + "            float rr = length(e);\n"
            + "            float disc = 1.0 - smoothstep(0.88, 1.0, rr);\n"
            + "            float lit = dot(e, vec2(-0.55, -0.83));\n"
            + "            float shade = 1.0 + 0.55 * lit * smoothstep(0.15, 1.0, rr);\n"
            + "            float spec = exp(-pow(length(e - vec2(-0.38, -0.42)) * 2.8, 2.0));\n"
            + "            vec3 c2 = (col * shade + vec3(0.85, 0.80, 0.35) * spec * 0.45 * uGlow) * max(a, 0.6);\n"
            + "            add = mix(add, c2, disc * filmHere);\n"
            + "        }\n"
            + "        float ra = uBubB[i].x;\n"
            + "        if (ra > 0.01) {\n"
            + "            float ring = exp(-pow((dl - A.w) / (0.03 * block), 2.0));\n"
            + "            add += uBright * 0.30 * ring * ra * filmHere;\n"
            + "        }\n"
            + "    }\n"
            + "    // слабый отсвет на земле у самого края (ночью заметно, днём нет)\n"
            + "    float spill = exp(-max(r - 0.95, 0.0) * 4.0) * (1.0 - smoothstep(1.0, 1.4, r));\n"
            + "    add += uMid * spill * 0.05 * (1.0 - a);\n"
            + "    gl_FragColor = vec4(add * uAlpha, a * uAlpha);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uTime;
    static int uFlow;
    static int uRadius;
    static int uSeed;
    static int uGlow;
    static int uAlpha;
    static int uBright;
    static int uMid;
    static int uDark;
    static int uBubA;
    static int uBubB;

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
            uFlow = GL20.glGetUniformLocation(p, "uFlow");
            uRadius = GL20.glGetUniformLocation(p, "uRadius");
            uSeed = GL20.glGetUniformLocation(p, "uSeed");
            uGlow = GL20.glGetUniformLocation(p, "uGlow");
            uAlpha = GL20.glGetUniformLocation(p, "uAlpha");
            uBright = GL20.glGetUniformLocation(p, "uBright");
            uMid = GL20.glGetUniformLocation(p, "uMid");
            uDark = GL20.glGetUniformLocation(p, "uDark");
            uBubA = GL20.glGetUniformLocation(p, "uBubA");
            uBubB = GL20.glGetUniformLocation(p, "uBubB");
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
