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
 * Шейдер «Пси-искажения»: вертикальная стена дрожащего воздуха. Стена это плоскость в мире (рисуется с обычной глубиной, поэтому то, что ближе
 * стены, её закрывает), а шейдер берёт копию кадра и подставляет вместо каждого пикселя соседний, смещённый волнами, что бегут по стене вверх
 * (как у гравитационных аномалий, только по плоскости). К воздуху добавлены бледно-лиловые вертикальные полосы и лёгкое остывание цвета: пси-поле.
 * Края (концы, низ, верх) мягко сходят на нет: формулу гасит {@code ru.despitechernobyl.core.anomaly.PsiWallRules#fade} (шейдер считает то же).
 * Копия глубины нужна, чтобы смещение не затягивало в стену то, что стоит перед ней.
 */
@SideOnly(Side.CLIENT)
final class PsiWallShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec2 vWall;\n"
            + "varying float vW;\n"
            + "void main() {\n"
            + "    vWall = gl_MultiTexCoord0.xy;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    vW = gl_Position.w;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform sampler2D uScene;\n"
            + "uniform sampler2D uDepth;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform vec2 uProj;\n"
            + "uniform float uTime;\n"
            + "uniform float uLength;\n"
            + "uniform float uHeight;\n"
            + "uniform float uPhase;\n"
            + "uniform float uAmpBlocks;\n"
            + "uniform float uGain;\n"
            + "varying vec2 vWall;\n"
            + "varying float vW;\n"
            + "float hash(vec2 p) {\n"
            + "    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);\n"
            + "}\n"
            + "float noise(vec2 p) {\n"
            + "    vec2 i = floor(p);\n"
            + "    vec2 f = fract(p);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);\n"
            + "}\n"
            + "void main() {\n"
            + "    float x = vWall.x;\n"
            + "    float y = vWall.y;\n"
            + "    float ends = smoothstep(0.0, 2.0, min(x, uLength - x));\n"
            + "    float fade = ends * smoothstep(0.0, 0.8, y) * smoothstep(0.0, 2.0, uHeight - y);\n"
            + "    if (fade < 0.002) discard;\n"
            + "    float t = uTime;\n"
            + "    float ph = uPhase;\n"
            + "    // волны бегут вверх; несколько слоёв шума разных размеров, чтобы не было повторов\n"
            + "    float n1 = noise(vec2(x * 0.8 + ph, y * 0.32 - t * 0.85));\n"
            + "    float n2 = noise(vec2(x * 2.1 + ph * 2.0 + 7.0, y * 0.75 - t * 1.6));\n"
            + "    float n3 = noise(vec2(x * 0.35 - ph, y * 0.12 - t * 0.35));\n"
            + "    float wave = (n1 - 0.5) * 1.5 + (n2 - 0.5) * 0.8 + (n3 - 0.5) * 1.2 + sin(x * 1.5 + y * 0.55 - t * 1.25 + ph) * 0.3;\n"
            + "    float lift = (n2 - 0.5) * 0.5 + sin(x * 2.3 - t * 1.9 + ph) * 0.2;\n"
            + "    // смещение в блоках переводим в экранное: ближе к игроку больше пикселей\n"
            + "    vec2 k = vec2(uProj.x, uProj.y) * 0.5 / max(vW, 0.1);\n"
            + "    vec2 off = vec2(wave, lift) * uAmpBlocks * fade * k;\n"
            + "    vec2 uv = gl_FragCoord.xy / uScreen;\n"
            + "    float myDepth = gl_FragCoord.z;\n"
            + "    vec2 suv = uv + off;\n"
            + "    if (texture2D(uDepth, suv).r < myDepth) suv = uv;\n"
            + "    vec3 col = texture2D(uScene, suv).rgb;\n"
            + "    // бледно-лиловые вертикальные полосы пси-поля и лёгкое остывание цвета\n"
            + "    float streak = smoothstep(0.58, 1.0, noise(vec2(x * 2.6 + ph * 3.0, y * 0.22 - t * 0.55)));\n"
            + "    float sheet = smoothstep(0.35, 0.9, noise(vec2(x * 0.5 - ph, y * 0.18 - t * 0.25)));\n"
            + "    vec3 tint = vec3(0.62, 0.40, 1.0);\n"
            + "    float luma = dot(col, vec3(0.299, 0.587, 0.114));\n"
            + "    col = mix(col, vec3(luma) * vec3(0.90, 0.86, 1.05) + vec3(0.03, 0.02, 0.06), 0.32 * fade * (0.5 + 0.5 * sheet));\n"
            + "    col += tint * (streak * 0.17 + sheet * 0.035) * fade;\n"
            + "    gl_FragColor = vec4(col, fade * uGain);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uScene;
    static int uDepth;
    static int uScreen;
    static int uProj;
    static int uTime;
    static int uLength;
    static int uHeight;
    static int uPhase;
    static int uAmpBlocks;
    static int uGain;

    private PsiWallShader() {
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
            uScene = GL20.glGetUniformLocation(p, "uScene");
            uDepth = GL20.glGetUniformLocation(p, "uDepth");
            uScreen = GL20.glGetUniformLocation(p, "uScreen");
            uProj = GL20.glGetUniformLocation(p, "uProj");
            uTime = GL20.glGetUniformLocation(p, "uTime");
            uLength = GL20.glGetUniformLocation(p, "uLength");
            uHeight = GL20.glGetUniformLocation(p, "uHeight");
            uPhase = GL20.glGetUniformLocation(p, "uPhase");
            uAmpBlocks = GL20.glGetUniformLocation(p, "uAmpBlocks");
            uGain = GL20.glGetUniformLocation(p, "uGain");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Psi wall shader is disabled: {}", e.toString());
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
