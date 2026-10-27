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
 * Шейдер стеклянной стенки шара «Плазмы»: освещение считается в каждом пикселе по точной нормали сферы (а не в вершинах сетки), поэтому на шаре нет
 * видимых многоугольников: ни на блике, ни на градиенте. Два режима ({@code uMode}): 0 это тёмно-синее стекло обычным смешиванием (держит цвет
 * на светлом небе), 1 это светящийся край и блик добавлением. К прозрачности добавлен лёгкий шум в одну градацию: пологие градиенты не разбиваются
 * на ступеньки. Если видеокарта не умеет шейдеры, {@link PlasmaGlobe} рисует стенку по-старому (цвет в вершинах).
 */
@SideOnly(Side.CLIENT)
final class PlasmaShellShader {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static final String VERTEX = "#version 120\n"
            + "varying vec3 vPos;\n"
            + "void main() {\n"
            + "    vPos = gl_Vertex.xyz;\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String FRAGMENT = "#version 120\n"
            + "uniform vec3 uCenter;\n"
            + "uniform vec3 uEye;\n"
            + "uniform vec3 uLight;\n"
            + "uniform vec3 uGlass;\n"
            + "uniform vec3 uGlow;\n"
            + "uniform float uGain;\n"
            + "uniform float uMode;\n"
            + "varying vec3 vPos;\n"
            + "float hash(vec2 p) {\n"
            + "    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);\n"
            + "}\n"
            + "void main() {\n"
            + "    vec3 n = normalize(vPos - uCenter);\n"
            + "    vec3 v = normalize(uEye - vPos);\n"
            + "    float d = dot(n, v);\n"
            + "    float edge = 1.0 - abs(d);\n"
            + "    float alpha = 0.05 + 0.50 * edge * edge * edge;\n"
            + "    float dither = (hash(gl_FragCoord.xy) - 0.5) / 255.0;\n"
            + "    if (uMode < 0.5) {\n"
            + "        gl_FragColor = vec4(uGlass, clamp((0.10 + 1.1 * alpha) * uGain + dither, 0.0, 1.0));\n"
            + "    } else {\n"
            + "        vec3 l = normalize(uLight);\n"
            + "        vec3 h = normalize(l + v);\n"
            + "        float front = step(0.0, d);\n"
            + "        float spec = pow(max(dot(n, h), 0.0), 70.0) * front;\n"
            + "        float sheen = pow(max(dot(n, l), 0.0), 5.0) * 0.10 * front;\n"
            + "        float hl = spec * 1.1 + sheen;\n"
            + "        vec3 col = mix(uGlow, vec3(1.0), min(1.0, hl * 1.4));\n"
            + "        gl_FragColor = vec4(col, clamp((alpha + 0.55 * hl) * uGain + dither, 0.0, 1.0));\n"
            + "    }\n"
            + "}\n";

    private static int program = -1;
    private static boolean failed;

    static int uCenter;
    static int uEye;
    static int uLight;
    static int uGlass;
    static int uGlow;
    static int uGain;
    static int uMode;

    private PlasmaShellShader() {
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
            uCenter = GL20.glGetUniformLocation(p, "uCenter");
            uEye = GL20.glGetUniformLocation(p, "uEye");
            uLight = GL20.glGetUniformLocation(p, "uLight");
            uGlass = GL20.glGetUniformLocation(p, "uGlass");
            uGlow = GL20.glGetUniformLocation(p, "uGlow");
            uGain = GL20.glGetUniformLocation(p, "uGain");
            uMode = GL20.glGetUniformLocation(p, "uMode");
            program = p;
            return true;
        } catch (RuntimeException e) {
            failed = true;
            LOG.error("Plasma shell shader is disabled: {}", e.toString());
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
