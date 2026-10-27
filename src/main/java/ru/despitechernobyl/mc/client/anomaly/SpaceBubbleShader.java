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
 * Шейдер «Пространственного пузыря» по видео-референсам автора. <b>Покой:</b> шар почти невидим, как слой стекла: по его поверхности медленно
 * плывут тонкие светлые дуги (линии «гребней» плавного трёхмерного шума по сфере), которые чуть искажают картинку за шаром. <b>Заряд:</b> поверхность
 * затягивается сеткой ярких белых нитей (те же гребни, но толще и ярче, их количество растёт с зарядом), шар сильнее линзит картинку. <b>Вспышка:</b> всё белеет
 * с лёгким сиреневым. <b>После вспышки</b> по шару расходятся и затухают концентрические кольца. Шум трёхмерный и меняется только плавно по времени, поэтому на
 * любой частоте кадров нет дёрганья. Картинку за шаром берём из копии кадра ({@link AnomalyDistortionRenderer#captureFrame}); копия глубины не даёт затянуть
 * в шар то, что стоит перед ним. Лёгкая прозрачность по краю силуэта (без многоугольников и жёсткой границы), шум в одну градацию против ступенек.
 */
@SideOnly(Side.CLIENT)
final class SpaceBubbleShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec3 vPos;\n"
            + "varying float vW;\n"
            + "void main() {\n"
            + "    vPos = gl_Vertex.xyz;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "    vW = gl_Position.w;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform sampler2D uScene;\n"
            + "uniform sampler2D uDepth;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform vec2 uProj;\n"
            + "uniform vec3 uCenter;\n"
            + "uniform vec3 uEye;\n"
            + "uniform vec3 uRight;\n"
            + "uniform vec3 uUp;\n"
            + "uniform float uRadius;\n"
            + "uniform float uTime;\n"
            + "uniform float uSeed;\n"
            + "uniform float uCharge;\n"
            + "uniform float uFlash;\n"
            + "uniform float uRipple;\n"
            + "uniform float uAlive;\n"
            + "varying vec3 vPos;\n"
            + "varying float vW;\n"
            + "float hash(vec3 p) {\n"
            + "    p = fract(p * 0.3183099 + 0.1);\n"
            + "    p *= 17.0;\n"
            + "    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));\n"
            + "}\n"
            + "float noise(vec3 x) {\n"
            + "    vec3 i = floor(x);\n"
            + "    vec3 f = fract(x);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),\n"
            + "               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec3 n = normalize(vPos - uCenter);\n"
            + "    vec3 v = normalize(uEye - vPos);\n"
            + "    float facing = abs(dot(n, v));\n"
            + "    float edge = 1.0 - facing;\n"
            + "    float t = uTime;\n"
            + "    // гребни плавного шума по сфере: линии, где шум проходит через 0.5; два слоя разного размера плывут в разные стороны\n"
            + "    vec3 p = n * 2.0 + vec3(uSeed);\n"
            + "    float a1 = noise(p + vec3(t * 0.07, -t * 0.05, t * 0.04));\n"
            + "    float a2 = noise(p * 2.3 + vec3(-t * 0.10, t * 0.08, t * 0.05) + 11.0);\n"
            + "    float r1 = 1.0 - abs(2.0 * a1 - 1.0);\n"
            + "    float r2 = 1.0 - abs(2.0 * a2 - 1.0);\n"
            + "    float a3 = noise(p * 4.1 + vec3(t * 0.13, t * 0.09, -t * 0.11) + 23.0);\n"
            + "    float r3 = 1.0 - abs(2.0 * a3 - 1.0);\n"
            + "    float thin = pow(r1, 70.0) * 0.9 + pow(r2, 90.0) * 0.6;\n"
            + "    float web = pow(r1, 22.0) + 0.9 * pow(r2, 28.0) + 0.8 * pow(r3, 34.0);\n"
            + "    // вспыхивание сети: медленно мерцает, у каждого пятна своя фаза\n"
            + "    float glint = 0.6 + 0.4 * noise(p * 3.1 + vec3(t * 1.3, t * 1.0, -t * 1.1));\n"
            + "    float charge = uCharge;\n"
            + "    // кольца после вспышки: бегут от центра диска к краю и затухают\n"
            + "    float ring = 0.0;\n"
            + "    if (uRipple > 0.0) {\n"
            + "        float k = sin((edge * 9.0 - (1.0 - uRipple) * 7.0) * 3.14159);\n"
            + "        ring = pow(0.5 + 0.5 * k, 10.0) * uRipple * uRipple;\n"
            + "    }\n"
            + "    // преломление: шар линзит картинку, сильнее у края и при заряде; гребни чуть сдвигают картинку вбок\n"
            + "    vec2 ns = vec2(dot(n, uRight), dot(n, uUp));\n"
            + "    float lens = (0.03 + 0.34 * edge * edge) * (1.0 + 0.9 * charge) * uAlive;\n"
            + "    float shiver = (thin * 0.06 + web * 0.10 * charge + ring * 0.12) * uRadius;\n"
            + "    vec2 off = (-ns * lens * uRadius + vec2(ns.y, -ns.x) * shiver) * uProj * 0.5 / max(vW, 0.1);\n"
            + "    vec2 uv = gl_FragCoord.xy / uScreen;\n"
            + "    float myDepth = gl_FragCoord.z;\n"
            + "    vec2 suv = uv + off;\n"
            + "    if (texture2D(uDepth, suv).r < myDepth) suv = uv;\n"
            + "    vec3 col = texture2D(uScene, suv).rgb;\n"
            + "    // покой: тонкие светлые дуги\n"
            + "    float arcs = thin * (0.10 + 0.40 * edge) * uAlive;\n"
            + "    col += vec3(0.9, 0.92, 1.0) * arcs * 0.40;\n"
            + "    // заряд: сеть белых нитей\n"
            + "    float net = web * glint * charge * (0.7 + 0.5 * edge);\n"
            + "    float luma = dot(col, vec3(0.299, 0.587, 0.114));\n"
            + "    col = mix(col, vec3(0.80, 0.82, 0.92) * (0.35 + luma * 0.55), 0.30 * charge);\n"
            + "    col += vec3(1.0, 0.98, 1.0) * net * 1.25;\n"
            + "    col = mix(col, col * vec3(0.95, 0.97, 1.03) + 0.02, 0.35 * uAlive);\n"
            + "    // кольца и вспышка (чуть сиреневая)\n"
            + "    col += vec3(0.85, 0.88, 1.0) * ring * 0.35;\n"
            + "    col = mix(col, vec3(0.90, 0.88, 1.0) + web * 0.25, clamp(uFlash * (0.95 - 0.3 * edge), 0.0, 1.0));\n"
            + "    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;\n"
            + "    float alpha = smoothstep(0.0, 0.05, facing) + dither;\n"
            + "    gl_FragColor = vec4(col, clamp(alpha, 0.0, 1.0));\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uScene;
    static int uDepth;
    static int uScreen;
    static int uProj;
    static int uCenter;
    static int uEye;
    static int uRight;
    static int uUp;
    static int uRadius;
    static int uTime;
    static int uSeed;
    static int uCharge;
    static int uFlash;
    static int uRipple;
    static int uAlive;

    private SpaceBubbleShader() {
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
            uCenter = GL20.glGetUniformLocation(p, "uCenter");
            uEye = GL20.glGetUniformLocation(p, "uEye");
            uRight = GL20.glGetUniformLocation(p, "uRight");
            uUp = GL20.glGetUniformLocation(p, "uUp");
            uRadius = GL20.glGetUniformLocation(p, "uRadius");
            uTime = GL20.glGetUniformLocation(p, "uTime");
            uSeed = GL20.glGetUniformLocation(p, "uSeed");
            uCharge = GL20.glGetUniformLocation(p, "uCharge");
            uFlash = GL20.glGetUniformLocation(p, "uFlash");
            uRipple = GL20.glGetUniformLocation(p, "uRipple");
            uAlive = GL20.glGetUniformLocation(p, "uAlive");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Space bubble shader is disabled: {}", e.toString());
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
