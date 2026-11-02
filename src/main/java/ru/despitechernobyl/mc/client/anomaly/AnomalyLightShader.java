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
 * Шейдер «света» аномалий («Электра», «Жарка»): цвет света и свечения задаёт вызывающий (голубой у электричества, тёплый оранжевый у огня). Два режима (uniform {@code uMode}), оба берут копию кадра:
 * <ul>
 * <li><b>0, свет:</b> затемняет весь мир (как будто глаз привык к вспышке) и подсвечивает голубым светом поверхности вокруг ядра: по
 * глубине кадра восстанавливается положение каждой точки в метрах от камеры, чем ближе к ядру, тем сильнее свет (цвет самой поверхности
 * умножается на свет, поэтому земля и стены проступают из темноты, как в референсе). Небо не подсвечивается.</li>
 * <li><b>1, свечение (bloom):</b> картинка «только молнии» (кадр с молниями минус кадр без них) размывается и добавляется к кадру: тонкие линии
 * получают мягкое сияние, а яркое небо и облака не светятся.</li>
 * </ul>
 * Если видеокарта не умеет шейдеры, ничего этого нет, остаются только сами молнии и пламя (один раз пишем причину в лог).
 */
@SideOnly(Side.CLIENT)
final class AnomalyLightShader {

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
            + "uniform sampler2D uBase;\n"
            + "uniform sampler2D uDepth;\n"
            + "uniform vec2 uScreen;\n"
            + "uniform float uMode;\n"
            + "uniform vec2 uCenter;\n"
            + "uniform vec3 uCenterEye;\n"
            + "uniform vec4 uProj;\n"
            + "uniform float uLightR;\n"
            + "uniform float uLight;\n"
            + "uniform float uDark;\n"
            + "uniform float uBloom;\n"
            + "uniform float uBloomPx;\n"
            + "uniform float uRegionPx;\n"
            + "uniform vec3 uTint;\n"
            + "uniform vec3 uBloomTint;\n"
            + "uniform float uOnly;\n"
            + "varying vec2 vUv;\n"
            + "void main() {\n"
            + "    vec3 scene = texture2D(uScene, vUv).rgb;\n"
            + "    vec3 col = scene;\n"
            + "    vec3 bloomAdd = vec3(0.0);\n"
            + "    if (uMode < 0.5) {\n"
            + "        float depth = texture2D(uDepth, vUv).r;\n"
            + "        col = scene * (1.0 - uDark);\n"
            + "        if (depth < 0.9999 && uLight > 0.001) {\n"
            + "            // положение точки в координатах камеры (метры): из глубины и параметров проекции\n"
            + "            float ze = -uProj.w / (depth * 2.0 - 1.0 + uProj.z);\n"
            + "            vec2 ndc = vUv * 2.0 - 1.0;\n"
            + "            vec3 pe = vec3(ndc.x * (-ze) / uProj.x, ndc.y * (-ze) / uProj.y, ze);\n"
            + "            float att = 1.0 - smoothstep(0.0, uLightR, length(pe - uCenterEye));\n"
            + "            att *= att;\n"
            + "            // освещённая поверхность. Ночью кадр почти чёрный, умножением света не проявить, поэтому берём условный цвет:\n"
            + "            // серый с оттенком самой поверхности (без её яркости), окрашиваем голубым светом и добавляем немного настоящего цвета\n"
            + "            vec3 hue = scene / (max(max(scene.r, scene.g), scene.b) + 0.03);\n"
            + "            vec3 alb = mix(vec3(0.5), hue * 0.55, 0.5);\n"
            + "            col += (uTint * alb * 1.4 + scene * 0.9) * att * uLight;\n"
            + "        }\n"
            + "    } else {\n"
            + "        // свечение: размытая картинка «только молнии» (кадр с молниями минус кадр без них)\n"
            + "        vec2 dpx = (vUv - uCenter) * uScreen;\n"
            + "        float region = 1.0 - smoothstep(0.55, 1.0, length(dpx) / uRegionPx);\n"
            + "        if (region > 0.001) {\n"
            + "            vec3 acc = vec3(0.0);\n"
            + "            float ws = 0.0;\n"
            + "            for (int i = 0; i < 14; i++) {\n"
            + "                float fi = float(i);\n"
            + "                float a = fi * 2.39996;\n"
            + "                float rr = sqrt((fi + 0.5) / 14.0);\n"
            + "                vec2 o = vec2(cos(a), sin(a)) * rr * uBloomPx / uScreen;\n"
            + "                float w = 1.0 - rr * 0.6;\n"
            + "                acc += max(texture2D(uScene, vUv + o).rgb - texture2D(uBase, vUv + o).rgb, vec3(0.0)) * w;\n"
            + "                acc += max(texture2D(uScene, vUv + o * 0.3).rgb - texture2D(uBase, vUv + o * 0.3).rgb, vec3(0.0)) * w;\n"
            + "                ws += w * 2.0;\n"
            + "            }\n"
            + "            bloomAdd = (acc / ws) * uBloom * region * uBloomTint;\n"
            + "            col += bloomAdd;\n"
            + "        }\n"
            + "    }\n"
            // uOnly: считаем только добавку свечения (для половинного разрешения: потом она добавляется к кадру)
            + "    gl_FragColor = vec4(uOnly > 0.5 ? bloomAdd : col, 1.0);\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uScreen;
    static int uScene;
    static int uBase;
    static int uDepth;
    static int uMode;
    static int uCenter;
    static int uCenterEye;
    static int uProj;
    static int uLightR;
    static int uLight;
    static int uDark;
    static int uBloom;
    static int uBloomPx;
    static int uRegionPx;
    static int uTint;
    static int uBloomTint;
    static int uOnly;

    private AnomalyLightShader() {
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
            uBase = GL20.glGetUniformLocation(p, "uBase");
            uDepth = GL20.glGetUniformLocation(p, "uDepth");
            uMode = GL20.glGetUniformLocation(p, "uMode");
            uCenter = GL20.glGetUniformLocation(p, "uCenter");
            uCenterEye = GL20.glGetUniformLocation(p, "uCenterEye");
            uProj = GL20.glGetUniformLocation(p, "uProj");
            uLightR = GL20.glGetUniformLocation(p, "uLightR");
            uLight = GL20.glGetUniformLocation(p, "uLight");
            uDark = GL20.glGetUniformLocation(p, "uDark");
            uBloom = GL20.glGetUniformLocation(p, "uBloom");
            uBloomPx = GL20.glGetUniformLocation(p, "uBloomPx");
            uRegionPx = GL20.glGetUniformLocation(p, "uRegionPx");
            uTint = GL20.glGetUniformLocation(p, "uTint");
            uBloomTint = GL20.glGetUniformLocation(p, "uBloomTint");
            uOnly = GL20.glGetUniformLocation(p, "uOnly");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Anomaly light shader is disabled: {}", e.toString());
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
