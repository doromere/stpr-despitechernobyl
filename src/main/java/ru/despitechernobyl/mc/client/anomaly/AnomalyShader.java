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
 * Шейдер искажения воздуха у аномалии. Берёт копию кадра и копию глубины, и внутри эллипса вокруг аномалии рисует кадр со смещёнными
 * пикселями: волны, бегущие вверх (марево), и расходящееся кольцо ударной волны при срабатывании. У «Воронки» в центре дополнительно
 * «купол»: по референсу автора (запись аномалии «Карусель», тихое состояние и ударные импульсы) картинка почти не меняется, а раз в
 * какое-то время вспыхивает бледно-серая матовая дымка: мягкий овал, внутри которого кадр размыт, обесцвечен, чуть светлее и дрожит.
 * Предметы, которые ближе к игроку, чем аномалия (по глубине), не искажаются. Края плавно сходят на нет, поэтому шва нет.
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
            + "uniform float uRingGain;\n"
            + "uniform float uFront;\n"
            + "uniform float uSwirl;\n"
            + "uniform float uCore;\n"
            + "uniform float uDome;\n"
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
            + "    float fade = min(1.0, uStrength * 3.0);\n"
            + "    float dome = 0.0;\n"
            + "    if (uCore > 0.0) {\n"
            + "        // купол ударной волны: мягкий овал в центре, края неровные\n"
            + "        float wob = 1.0 + 0.10 * (noise(vec2(atan(d.y, d.x) * 2.0, uTime * 0.6)) - 0.5);\n"
            + "        dome = (1.0 - smoothstep(0.45, 1.0, r / (uCore * wob))) * uDome * fade;\n"
            + "    }\n"
            + "    if (uSwirl > 0.0) {\n"
            + "        float k = 1.0 - r;\n"
            + "        k = k * k;\n"
            + "        float a = uSwirl * k * 1.6 + 0.12 * sin(uTime * 2.0 + r * 9.0) * k;\n"
            + "        float c = cos(a);\n"
            + "        float s = sin(a);\n"
            + "        vec2 rd = vec2(d.x * c - d.y * s, d.x * s + d.y * c) * (1.0 + 0.16 * uSwirl * k);\n"
            + "        off = (rd - d) * uRadius * fade + n * uAmp * edge * uStrength * 0.5;\n"
            + "    }\n"
            + "    off += n * uAmp * dome * 1.6;\n"
            + "    if (uPulse >= 0.0) {\n"
            + "        float ring = exp(-pow((r - uPulse) * 7.0, 2.0)) * uRingGain;\n"
            + "        off += normalize(d + vec2(0.0001)) * uRadius * 0.35 * ring;\n"
            + "    }\n"
            + "    if (texture2D(uDepth, vUv).r < uFront) discard;\n"
            + "    vec2 suv = vUv + off;\n"
            + "    if (texture2D(uDepth, suv).r < uFront) suv = vUv;\n"
            + "    vec3 col = texture2D(uScene, suv).rgb;\n"
            + "    if (uCore > 0.0) {\n"
            + "        if (dome > 0.001) {\n"
            + "            // матовое стекло: размытие несколькими выборками по кругу\n"
            + "            float step = 0.028 * dome;\n"
            + "            vec3 acc = col;\n"
            + "            for (int i = 0; i < 8; i++) {\n"
            + "                float ang = float(i) * 0.785398 + uTime * 0.4;\n"
            + "                vec2 o = vec2(cos(ang), sin(ang)) * uRadius * step * (0.55 + 0.45 * fract(float(i) * 0.618));\n"
            + "                vec2 q = suv + o;\n"
            + "                if (texture2D(uDepth, q).r < uFront) q = suv;\n"
            + "                acc += texture2D(uScene, q).rgb;\n"
            + "            }\n"
            + "            col = mix(col, acc / 9.0, min(1.0, dome * 1.1));\n"
            + "            // бледно-серая дымка: обесцвечивание, холодный оттенок, чуть светлее, мелкая зернистость\n"
            + "            float luma = dot(col, vec3(0.299, 0.587, 0.114));\n"
            + "            vec3 haze = vec3(luma) * vec3(0.96, 1.0, 1.05) + vec3(0.045, 0.055, 0.065);\n"
            + "            col = mix(col, haze, dome * 0.8);\n"
            + "            col += (hash(vUv * 900.0 + uTime) - 0.5) * 0.05 * dome;\n"
            + "        }\n"
            + "    } else {\n"
            + "        col *= 1.0 + 0.05 * edge * sin(d.y * 15.0 - rise * 1.3);\n"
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
    static int uRingGain;
    static int uFront;
    static int uSwirl;
    static int uCore;
    static int uDome;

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
            uRingGain = GL20.glGetUniformLocation(p, "uRingGain");
            uFront = GL20.glGetUniformLocation(p, "uFront");
            uSwirl = GL20.glGetUniformLocation(p, "uSwirl");
            uCore = GL20.glGetUniformLocation(p, "uCore");
            uDome = GL20.glGetUniformLocation(p, "uDome");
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
