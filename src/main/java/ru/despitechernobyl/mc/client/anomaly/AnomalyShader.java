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
 * Шейдер искажения воздуха у аномалии. У «Воронки» дополнительно «гравитационная линза» в центре: тёмное ядро, яркое кольцо у горизонта,
 * спиральные рукава света, закрутка и хроматическая аберрация, вспышка при разряде (режим включается uniform-ом uCore). Берёт копию кадра и копию глубины, и внутри эллипса вокруг аномалии рисует кадр со смещёнными
 * пикселями: волны, бегущие вверх (марево), и расходящееся кольцо ударной волны при срабатывании. Предметы, которые ближе к игроку,
 * чем аномалия (по глубине), не искажаются. Края плавно сходят на нет, поэтому шва нет.
 * Если видеокарта не поддерживает шейдеры или они не собрались, искажения просто нет (один раз пишем причину в лог).
 */
@SideOnly(Side.CLIENT)
final class AnomalyShader {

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
            + "uniform vec2 uCenter;\n"
            + "uniform vec2 uRadius;\n"
            + "uniform float uTime;\n"
            + "uniform float uAmp;\n"
            + "uniform float uStrength;\n"
            + "uniform float uPulse;\n"
            + "uniform float uFront;\n"
            + "uniform float uSwirl;\n"
            + "uniform float uCore;\n"
            + "uniform float uCharge;\n"
            + "varying vec2 vUv;\n"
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
            + "    vec2 d = (vUv - uCenter) / uRadius;\n"
            + "    float r = length(d);\n"
            + "    if (r >= 1.0) discard;\n"
            + "    float edge = 1.0 - smoothstep(0.45, 1.0, r);\n"
            + "    float rise = uTime * 2.6;\n"
            + "    vec2 n;\n"
            + "    n.x = sin(d.y * 11.0 - rise + d.x * 3.0) + 0.5 * sin(d.y * 23.0 - rise * 1.7 - d.x * 5.0);\n"
            + "    n.y = cos(d.x * 9.0 + uTime * 1.9 + d.y * 4.0) * 0.6;\n"
            + "    vec2 off = n * uAmp * edge * uStrength;\n"
            + "    float coreEff = uCore;\n"
            + "    float fade = min(1.0, uStrength * 3.0);\n"
            + "    vec2 sd = d;\n"
            + "    if (uSwirl > 0.0) {\n"
            + "        float k = 1.0 - r;\n"
            + "        k = k * k;\n"
            + "        float a = uSwirl * k * 2.4 + 0.18 * sin(uTime * 2.2 + r * 9.0) * k;\n"
            + "        float c = cos(a);\n"
            + "        float s = sin(a);\n"
            + "        vec2 rd = vec2(d.x * c - d.y * s, d.x * s + d.y * c) * (1.0 + 0.30 * uSwirl * k);\n"
            + "        if (uCore > 0.0) {\n"
            + "            if (uPulse >= 0.0) coreEff = uCore * mix(0.30, 1.0, smoothstep(0.0, 0.55, uPulse));\n"
            + "            float r2 = length(rd);\n"
            + "            float bend = coreEff * coreEff * (0.9 + 0.7 * uCharge) / (r2 + 0.06);\n"
            + "            rd = rd * (1.0 + bend / max(r2, 0.001));\n"
            + "        }\n"
            + "        sd = rd;\n"
            + "        off = (rd - d) * uRadius * fade + n * uAmp * edge * uStrength * 0.35;\n"
            + "    }\n"
            + "    if (uPulse >= 0.0) {\n"
            + "        float ring = exp(-pow((r - uPulse) * 7.0, 2.0)) * (1.0 - uPulse * 0.6);\n"
            + "        off += normalize(d + vec2(0.0001)) * uRadius * 0.35 * ring;\n"
            + "    }\n"
            + "    if (texture2D(uDepth, vUv).r < uFront) discard;\n"
            + "    vec2 suv = vUv + off;\n"
            + "    if (texture2D(uDepth, suv).r < uFront) suv = vUv;\n"
            + "    vec3 col;\n"
            + "    if (uCore > 0.0) {\n"
            + "        float ca = 0.012 * fade * (0.5 + uCharge) * smoothstep(0.0, 0.5, coreEff * 3.0 - r);\n"
            + "        vec2 dir = normalize(d + vec2(0.0001)) * uRadius;\n"
            + "        col.r = texture2D(uScene, suv + dir * ca).r;\n"
            + "        col.g = texture2D(uScene, suv).g;\n"
            + "        col.b = texture2D(uScene, suv - dir * ca).b;\n"
            + "    } else {\n"
            + "        col = texture2D(uScene, suv).rgb;\n"
            + "        col *= 1.0 + 0.05 * edge * sin(d.y * 15.0 - rise * 1.3);\n"
            + "    }\n"
            + "    if (uCore > 0.0) {\n"
            + "        float ang = atan(d.y, d.x);\n"
            + "        float horizon = coreEff * 0.55;\n"
            + "        float rim = coreEff * 0.66;\n"
            + "        float live = fade * (1.0 - smoothstep(0.7, 1.0, r));\n"
            + "        // спиральные рукава света, закрученные к центру и бегущие внутрь\n"
            + "        float armsPhase = ang * 3.0 - log(r + 0.03) * 6.5 + uTime * (1.6 + 3.2 * uCharge);\n"
            + "        float arms = pow(0.5 + 0.5 * sin(armsPhase), 5.0);\n"
            + "        arms *= 0.6 + 0.8 * noise(vec2(ang * 4.0 + uTime * 0.7, r * 14.0 - uTime * 2.0));\n"
            + "        float armsMask = smoothstep(horizon, rim + 0.05, r) * (1.0 - smoothstep(coreEff * 1.7, coreEff * 4.2, r));\n"
            + "        vec3 glow = mix(vec3(0.45, 0.30, 0.95), vec3(0.85, 0.80, 1.0), arms);\n"
            + "        col += glow * arms * armsMask * (0.30 + 0.65 * uCharge) * live;\n"
            + "        // яркое кольцо у горизонта\n"
            + "        float ringGlow = exp(-pow((r - rim) / (0.018 + 0.012 * uCharge), 2.0));\n"
            + "        col += vec3(0.80, 0.65, 1.0) * ringGlow * (0.55 + 0.9 * uCharge) * live;\n"
            + "        col += vec3(0.30, 0.18, 0.60) * exp(-pow((r - rim) / 0.09, 2.0)) * 0.35 * (0.6 + uCharge) * live;\n"
            + "        // тёмное ядро: клубящаяся тьма вместо картинки\n"
            + "        float inside = 1.0 - smoothstep(horizon * 0.85, horizon * 1.1, r);\n"
            + "        float swirlNoise = noise(vec2(ang * 3.0 + uTime * 1.3 - r * 18.0, r * 9.0 - uTime * 2.2));\n"
            + "        vec3 darkCol = vec3(0.012, 0.006, 0.030) + vec3(0.07, 0.03, 0.15) * swirlNoise * smoothstep(0.0, horizon, r);\n"
            + "        col = mix(col, darkCol, inside * live);\n"
            + "        // вспышка при разряде\n"
            + "        if (uPulse >= 0.0) {\n"
            + "            float flash = pow(1.0 - uPulse, 3.0) * exp(-r * 2.4);\n"
            + "            col += vec3(0.85, 0.75, 1.0) * flash * 0.9 * live;\n"
            + "        }\n"
            + "    }\n"
            + "    gl_FragColor = vec4(col, 1.0);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uScreen;
    static int uScene;
    static int uDepth;
    static int uCenter;
    static int uRadius;
    static int uTime;
    static int uAmp;
    static int uStrength;
    static int uPulse;
    static int uFront;
    static int uSwirl;
    static int uCore;
    static int uCharge;

    private AnomalyShader() {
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
            uScreen = GL20.glGetUniformLocation(p, "uScreen");
            uScene = GL20.glGetUniformLocation(p, "uScene");
            uDepth = GL20.glGetUniformLocation(p, "uDepth");
            uCenter = GL20.glGetUniformLocation(p, "uCenter");
            uRadius = GL20.glGetUniformLocation(p, "uRadius");
            uTime = GL20.glGetUniformLocation(p, "uTime");
            uAmp = GL20.glGetUniformLocation(p, "uAmp");
            uStrength = GL20.glGetUniformLocation(p, "uStrength");
            uPulse = GL20.glGetUniformLocation(p, "uPulse");
            uFront = GL20.glGetUniformLocation(p, "uFront");
            uSwirl = GL20.glGetUniformLocation(p, "uSwirl");
            uCore = GL20.glGetUniformLocation(p, "uCore");
            uCharge = GL20.glGetUniformLocation(p, "uCharge");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Anomaly distortion shader is disabled: {}", e.toString());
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
