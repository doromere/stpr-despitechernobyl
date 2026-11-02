package ru.despitechernobyl.mc.client.emission;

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
 * Шейдер неба выброса: небо считается в каждом пикселе по направлению взгляда и времени, поэтому оно живое.
 * Что рисует (по референсам автора: красная Припять с молниями, красное небо с тёмной тучей, огромные багровые тучи с жёлтым зареем):
 * <ul>
 * <li>градиент от кроваво-тёмного зенита к раскалённому горизонту и большое пятно зарева (жёлто-белое ядро, оранжевая корона), оно «дышит»;</li>
 * <li>клубящиеся тучи: шум с искажением (3D, время идёт по третьей оси, поэтому тучи меняются и плывут), по перспективе сходятся к горизонту;
 *     свет с той стороны, где зарево, даёт яркие края и тёмные тела туч;</li>
 * <li>живое небо без общего разворота: тучи кипят и плывут по ветру, низкий слой рваных клочьев идёт быстрее и в другую сторону (глубина),
       зарево мерцает, внутри туч вспыхивают очаги света; в зените растёт тёмное «око» (как тёмная туча на втором референсе), оно дышит;</li>
 * <li>молнии внутри туч: до четырёх сиреневых пятен света в тучах, пока бьют молнии; вспышка подсвечивает всё небо;</li>
 * <li>красная дымка у горизонта под цвет тумана (шов с землёй не виден).</li>
 * </ul>
 * Если видеокарта не умеет шейдеры, игра берёт небо-картинку ({@code emission_*.png}).
 */
@SideOnly(Side.CLIENT)
final class EmissionSkyShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec3 vDir;\n"
            + "void main() {\n"
            + "    vDir = gl_Vertex.xyz;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform float uTime;\n"
            + "uniform float uIntensity;\n"
            + "uniform float uBreath;\n"
            + "uniform float uFlash;\n"
            + "uniform float uFade;\n"
            + "uniform vec3 uGlowDir;\n"
            + "uniform vec3 uFog;\n"
            + "uniform vec4 uSpot0;\n"
            + "uniform vec4 uSpot1;\n"
            + "uniform vec4 uSpot2;\n"
            + "uniform vec4 uSpot3;\n"
            + "varying vec3 vDir;\n"
            + "float hash(vec3 p) {\n"
            + "    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));\n"
            + "    p *= 17.0;\n"
            + "    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));\n"
            + "}\n"
            + "float noise(vec3 x) {\n"
            + "    vec3 i = floor(x);\n"
            + "    vec3 f = fract(x);\n"
            + "    f = f * f * (3.0 - 2.0 * f);\n"
            + "    return mix(mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x),\n"
            + "                   mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),\n"
            + "               mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x),\n"
            + "                   mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);\n"
            + "}\n"
            + "float fbm(vec3 p) {\n"
            + "    float s = 0.0;\n"
            + "    float a = 0.5;\n"
            + "    for (int i = 0; i < 5; i++) {\n"
            + "        s += a * noise(p);\n"
            + "        p = p * 2.03 + vec3(1.7, 9.2, 3.1);\n"
            + "        a *= 0.5;\n"
            + "    }\n"
            + "    return s;\n"
            + "}\n"
            + "float spotLight(vec3 d, vec4 s) {\n"
            + "    if (s.w <= 0.0) {\n"
            + "        return 0.0;\n"
            + "    }\n"
            + "    float ang = acos(clamp(dot(d, s.xyz), -1.0, 1.0));\n"
            + "    return s.w * exp(-ang * ang * 40.0);\n"
            + "}\n"
            + "float fbm4(vec3 p) {\n"
            + "    float s = 0.0;\n"
            + "    float a = 0.5;\n"
            + "    for (int i = 0; i < 4; i++) {\n"
            + "        s += a * noise(p);\n"
            + "        p = p * 2.07 + vec3(3.3, 1.9, 7.4);\n"
            + "        a *= 0.5;\n"
            + "    }\n"
            + "    return s;\n"
            + "}\n"
            + "void main() {\n"
            + "    vec3 d = normalize(vDir);\n"
            + "    float y = d.y;\n"
            + "    float I = uIntensity;\n"
            + "    float t = uTime;\n"
            // ниже горизонта небо закрыто землёй: там только цвет тумана (раньше считались тучи, а потом результат затирался), считаем сразу
            + "    if (y < 0.0) {\n"
            + "        vec3 below = mix(uFog, uFog * 0.45, clamp(-y * 3.0, 0.0, 1.0)) * uFade;\n"
            + "        below += (hash(vec3(gl_FragCoord.xy, uTime)) - 0.5) / 255.0;\n"
            + "        gl_FragColor = vec4(max(below, vec3(0.0)), 1.0);\n"
            + "        return;\n"
            + "    }\n"
            + "    float up = y;\n"
            + "    vec2 q = d.xz / (up * 0.85 + 0.30);\n"
            // верхний слой: тучи кипят (третья ось шума бежит быстро) и плывут по ветру; общего разворота неба нет
            + "    vec3 p = vec3(q * 0.72 + vec2(t * 0.060, t * 0.026), t * 0.115);\n"
            + "    float warp = fbm(p * 0.55 + vec3(4.0, 1.0, 7.0) + vec3(t * 0.020, -t * 0.012, t * 0.040));\n"
            + "    vec3 w = vec3(warp * 1.6, -warp * 1.1, warp * 0.5);\n"
            + "    float dens = fbm(p + w);\n"
            + "    dens += (fbm(p * 3.3 + w * 0.6 + vec3(5.0) + vec3(0.0, 0.0, t * 0.09)) - 0.5) * 0.38;\n"
            + "    float cover = smoothstep(0.36 - 0.10 * I, 0.66, dens);\n"
            // освещение кромки считаем только там, где туча есть (вне туч оно ни на что не влияет)
            + "    float lit = 0.5;\n"
            + "    if (cover > 0.0) {\n"
            + "        vec2 gl2 = normalize(uGlowDir.xz + vec2(0.0001, 0.0)) * 0.16;\n"
            + "        float dens2 = fbm(p + w + vec3(gl2, 0.0)) + (fbm((p + vec3(gl2, 0.0)) * 3.3 + w * 0.6 + vec3(5.0) + vec3(0.0, 0.0, t * 0.09)) - 0.5) * 0.38;\n"
            + "        lit = clamp(0.50 + (dens - dens2) * 9.0, 0.0, 1.0);\n"
            + "    }\n"
            // небо без туч: кроваво-тёмный зенит, раскалённый горизонт
            + "    vec3 zenithCol = mix(vec3(0.20, 0.025, 0.02), vec3(0.07, 0.008, 0.012), I);\n"
            + "    vec3 midCol = mix(vec3(0.62, 0.15, 0.05), vec3(0.34, 0.035, 0.03), I);\n"
            + "    vec3 horizonCol = mix(vec3(0.95, 0.38, 0.10), vec3(0.55, 0.10, 0.05), I);\n"
            + "    vec3 sky = mix(horizonCol, midCol, smoothstep(0.0, 0.28, y));\n"
            + "    sky = mix(sky, zenithCol, smoothstep(0.22, 0.95, y));\n"
            + "    vec3 gd = normalize(uGlowDir);\n"
            + "    float g = max(dot(d, gd), 0.0);\n"
            // зарево «дышит» глубже и мерцает: огонь за тучами не горит ровно
            + "    float flick = 0.86 + 0.28 * noise(vec3(t * 0.85, 1.3, 7.1)) + 0.10 * noise(vec3(t * 3.1, 5.2, 2.2)) - 0.05;\n"
            + "    float glowAmt = (0.70 + 0.52 * uBreath) * flick * (1.0 - 0.25 * I);\n"
            + "    sky += vec3(1.0, 0.50, 0.14) * pow(g, 3.0) * 0.95 * glowAmt;\n"
            + "    sky += vec3(1.0, 0.78, 0.38) * pow(g, 14.0) * 1.15 * glowAmt;\n"
            + "    sky += vec3(1.0, 0.95, 0.70) * pow(g, 90.0) * 1.8 * glowAmt;\n"
            // тучи: тёмное тело и яркая кромка со стороны зарева
            + "    vec3 cloudDark = mix(vec3(0.11, 0.012, 0.02), vec3(0.035, 0.004, 0.008), I);\n"
            + "    vec3 cloudLit = mix(vec3(1.0, 0.58, 0.17), vec3(0.92, 0.24, 0.08), I) * (0.80 + 0.9 * pow(g, 2.0)) * glowAmt;\n"
            + "    vec3 cloud = mix(cloudDark, cloudLit, pow(lit, 1.4) * (0.35 + 0.65 * smoothstep(0.0, 0.6, g + 0.25)));\n"
            + "    float cloudMask = cover * smoothstep(-0.06, 0.12, y);\n"
            + "    vec3 col = mix(sky, cloud, cloudMask * 0.92);\n"
            // низкий слой: рваные тёмные клочья идут быстрее и в другую сторону (параллакс, глубина), освещены снизу заревом
            + "    if (y < 0.85) {\n"
            + "        vec2 q2 = d.xz / (up * 0.55 + 0.17);\n"
            + "        vec3 p2 = vec3(q2 * 1.25 + vec2(-t * 0.140, t * 0.050), t * 0.170);\n"
            + "        float sc = fbm4(p2 + vec3(2.0, 8.0, 3.0));\n"
            + "        float scudMask = smoothstep(0.52 - 0.14 * I, 0.80, sc) * smoothstep(0.0, 0.10, y) * (1.0 - smoothstep(0.38, 0.85, y)) * (0.30 + 0.70 * I);\n"
            + "        if (scudMask > 0.0) {\n"
            + "            float sc2 = fbm4(p2 + vec3(2.0, 8.0, 3.0) + vec3(0.0, 0.10, 0.0));\n"
            + "            float scudLit = clamp(0.35 + (sc2 - sc) * 7.0, 0.0, 1.0);\n"
            + "            vec3 scudCol = mix(cloudDark * 0.6, cloudLit * 0.55, scudLit * (0.30 + 0.7 * smoothstep(0.0, 0.6, g + 0.3)));\n"
            + "            col = mix(col, scudCol, scudMask * 0.85);\n"
            + "        }\n"
            + "    }\n"
            // тёмное око в зените (дышит, не вращается)
            + "    float eye = smoothstep(0.45, 0.98, y) * I * (0.80 + 0.35 * uBreath);\n"
            + "    col = mix(col, col * vec3(0.30, 0.22, 0.25), clamp(eye, 0.0, 1.0) * 0.65);\n"
            // вспышки внутри туч: пятно-«очаг» живёт несколько секунд, а внутри него свет быстро мигает
            + "    float act = smoothstep(0.52, 0.80, noise(vec3(q * 0.50 + vec2(8.0, 3.0), t * 0.22)));\n"
            + "    float tw = smoothstep(0.42, 0.85, noise(vec3(q * 1.10, t * 5.5)));\n"
            + "    float sheet = act * tw * cloudMask * (0.20 + 0.80 * I) * (0.4 + 0.6 * dens);\n"
            + "    vec3 boltTint = vec3(0.82, 0.62, 1.0);\n"
            + "    col += boltTint * sheet * 0.55;\n"
            // молнии внутри туч и вспышка на всё небо
            + "    float spots = spotLight(d, uSpot0) + spotLight(d, uSpot1) + spotLight(d, uSpot2) + spotLight(d, uSpot3);\n"
            + "    col += boltTint * spots * (0.25 + 0.95 * cloudMask) * 1.4;\n"
            + "    col = mix(col, col * 1.7 + boltTint * 0.28, clamp(uFlash, 0.0, 1.0) * (0.35 + 0.5 * cloudMask));\n"
            // дымка у горизонта под цвет тумана и земля внизу
            + "    float haze = exp(-abs(y) * mix(6.0, 9.0, I));\n"
            + "    col = mix(col, uFog, clamp(haze, 0.0, 1.0) * 0.62);\n"
            + "    col *= uFade;\n"
            + "    col += (hash(vec3(gl_FragCoord.xy, uTime)) - 0.5) / 255.0;\n"
            + "    gl_FragColor = vec4(max(col, vec3(0.0)), 1.0);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uTime;
    static int uIntensity;
    static int uBreath;
    static int uFlash;
    static int uFade;
    static int uGlowDir;
    static int uFog;
    static final int[] SPOT = new int[4];

    private EmissionSkyShader() {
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
            uIntensity = GL20.glGetUniformLocation(p, "uIntensity");
            uBreath = GL20.glGetUniformLocation(p, "uBreath");
            uFlash = GL20.glGetUniformLocation(p, "uFlash");
            uFade = GL20.glGetUniformLocation(p, "uFade");
            uGlowDir = GL20.glGetUniformLocation(p, "uGlowDir");
            uFog = GL20.glGetUniformLocation(p, "uFog");
            for (int i = 0; i < 4; i++) {
                SPOT[i] = GL20.glGetUniformLocation(p, "uSpot" + i);
            }
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Emission sky shader is disabled (the picture sky is used instead): {}", e.toString());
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
