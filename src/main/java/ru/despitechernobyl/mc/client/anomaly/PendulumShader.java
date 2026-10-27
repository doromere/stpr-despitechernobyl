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
 * Шейдер волны «Маятника»: вытянутый поперёк полосы эллипсоид сжатого воздуха, который ходит по коридору туда-обратно. Рисуется с обычной глубиной,
 * а шейдер берёт копию кадра и сильно линзит её по нормали эллипсоида (картинка за волной выгибается и смещается, как у гравитационных аномалий).
 * Поверх: тонкие холодные дуги (гребни плавного трёхмерного шума, как у пузыря), полосы-кольца, которые бегут вдоль полосы в сторону движения волны,
 * подсветка «передней кромки» (яркая сторона, куда идёт волна; чем быстрее волна, тем ярче) и белая вспышка при ударе. Края сглажены (прозрачность по
 * силуэту), шум в одну градацию против ступенек. Нормаль эллипсоида считается в каждом пикселе, поэтому форма гладкая.
 */
@SideOnly(Side.CLIENT)
final class PendulumShader {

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
            + "uniform vec3 uScale;\n"
            + "uniform vec3 uEye;\n"
            + "uniform vec3 uRight;\n"
            + "uniform vec3 uUp;\n"
            + "uniform vec3 uTravel;\n"
            + "uniform float uSpeed;\n"
            + "uniform float uTime;\n"
            + "uniform float uSeed;\n"
            + "uniform float uHit;\n"
            + "uniform float uAmp;\n"
            + "uniform float uBright;\n"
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
            + "    vec3 rel = vPos - uCenter;\n"
            + "    vec3 n = normalize(rel / (uScale * uScale));\n"
            + "    vec3 v = normalize(uEye - vPos);\n"
            + "    float facing = abs(dot(n, v));\n"
            + "    float edge = 1.0 - facing;\n"
            + "    float t = uTime;\n"
            + "    vec3 q = rel / uScale;\n"
            + "    float along = dot(q, uTravel);\n"
            + "    // тонкие холодные дуги по поверхности\n"
            + "    vec3 p = q * 2.2 + vec3(uSeed);\n"
            + "    float a1 = noise(p + vec3(t * 0.11, -t * 0.08, t * 0.07));\n"
            + "    float a2 = noise(p * 2.1 + vec3(-t * 0.15, t * 0.1, t * 0.09) + 7.0);\n"
            + "    float r1 = 1.0 - abs(2.0 * a1 - 1.0);\n"
            + "    float r2 = 1.0 - abs(2.0 * a2 - 1.0);\n"
            + "    float arcs = pow(r1, 40.0) * 0.9 + pow(r2, 55.0) * 0.6;\n"
            + "    // кольца, бегущие вдоль полосы в сторону движения волны\n"
            + "    float bands = pow(0.5 + 0.5 * sin(along * 8.0 - t * 4.0 * (0.4 + uSpeed)), 5.0);\n"
            + "    // передняя кромка: сторона, куда идёт волна, ярче (чем быстрее волна, тем сильнее)\n"
            + "    float lead = smoothstep(0.1, 1.0, along) * (0.25 + 0.75 * uSpeed);\n"
            + "    // сильная линза: картинка за волной выгибается и смещается\n"
            + "    vec2 ns = vec2(dot(n, uRight), dot(n, uUp));\n"
            + "    float avg = (uScale.x + uScale.y + uScale.z) / 3.0;\n"
            + "    // фронт сжатия: тонкий слой, который сдвигает картинку вперёд (uAmp > 0), за ним слои разрежения и сжатия слабее и с обратным знаком\n"
            + "    float lens = (0.10 + 0.75 * edge * edge + 0.55 * facing) * (0.6 + 0.8 * uSpeed) * uAmp + 0.25 * uHit * edge;\n"
            + "    float shiver = (arcs * 0.10 + bands * 0.06) * avg;\n"
            + "    vec2 off = (-ns * lens * avg + vec2(ns.y, -ns.x) * shiver) * uProj * 0.5 / max(vW, 0.1);\n"
            + "    vec2 uv = gl_FragCoord.xy / uScreen;\n"
            + "    float myDepth = gl_FragCoord.z;\n"
            + "    vec2 suv = uv + off;\n"
            + "    if (texture2D(uDepth, suv).r < myDepth) suv = uv;\n"
            + "    vec3 col = texture2D(uScene, suv).rgb;\n"
            + "    col = mix(col, col * vec3(0.90, 0.95, 1.06) + 0.015, 0.4);\n"
            + "    col += vec3(0.80, 0.88, 1.0) * arcs * (0.10 + 0.45 * edge) * 0.25 * abs(uAmp);\n"
            + "    col += vec3(0.75, 0.86, 1.0) * bands * (0.05 + 0.25 * edge) * (0.3 + 0.7 * uSpeed) * 0.5 * abs(uAmp);\n"
            + "    col += vec3(0.80, 0.90, 1.0) * uBright * (0.12 + 0.75 * pow(edge, 1.6)) * (0.5 + 0.5 * uSpeed);\n"
            + "    col = mix(col, vec3(0.92, 0.95, 1.0), clamp(uHit * 0.55 * (1.0 - 0.4 * edge), 0.0, 1.0));\n"
            + "    float dither = (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;\n"
            + "    float alpha = smoothstep(0.0, 0.06, facing) + dither;\n"
            + "    gl_FragColor = vec4(col, clamp(alpha, 0.0, 1.0));\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uScene;
    static int uDepth;
    static int uScreen;
    static int uProj;
    static int uCenter;
    static int uScale;
    static int uEye;
    static int uRight;
    static int uUp;
    static int uTravel;
    static int uSpeed;
    static int uTime;
    static int uSeed;
    static int uHit;
    static int uAmp;
    static int uBright;

    private PendulumShader() {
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
            uScale = GL20.glGetUniformLocation(p, "uScale");
            uEye = GL20.glGetUniformLocation(p, "uEye");
            uRight = GL20.glGetUniformLocation(p, "uRight");
            uUp = GL20.glGetUniformLocation(p, "uUp");
            uTravel = GL20.glGetUniformLocation(p, "uTravel");
            uSpeed = GL20.glGetUniformLocation(p, "uSpeed");
            uTime = GL20.glGetUniformLocation(p, "uTime");
            uSeed = GL20.glGetUniformLocation(p, "uSeed");
            uHit = GL20.glGetUniformLocation(p, "uHit");
            uAmp = GL20.glGetUniformLocation(p, "uAmp");
            uBright = GL20.glGetUniformLocation(p, "uBright");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Pendulum shader is disabled: {}", e.toString());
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
