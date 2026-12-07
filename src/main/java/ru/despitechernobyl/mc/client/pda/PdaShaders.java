package ru.despitechernobyl.mc.client.pda;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.pda.PdaInterference;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Два лёгких GLSL 1.20 шейдера для 3D-ПДА:
 *   1) Корпус ПДА (pda_body):
 *      - настоящая normal-карта (pda_body_n.png) через экранные производные dFdx/dFdy + матовая микро-фактура;
 *      - честная темнота корпуса ночью (без искусственной подсветки) + живой отражённый свет от экрана на рамку и кнопки;
 *      - два реальных светящихся светодиода в левом верхнем углу корпуса:
 *        красный (враждебный моб в радиусе 30 м) / зелёный (рядом чисто), с мягким ореолом на пластике.
 *   2) 3D-экран ПДА (pda_screen):
 *      - ощущение светящегося ЖК-дисплея под защитным стеклом (мягкое внутреннее свечение подсветки,
 *        утопленная тень рамки, живой блик стекла при наклоне, едва заметная ЖК-матрица — без зелёной полоски);
 *      - радиопомехи и глитч при пси-излучении, сильной радиации и выбросе.
 */
@SideOnly(Side.CLIENT)
public final class PdaShaders {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final ResourceLocation BODY_NORMAL_TEX = new ResourceLocation(Reference.MOD_ID, "textures/pda/pda_body_n.png");

    private static final String COMMON_VS = "#version 120\n"
            + "varying vec2 vUv;\n"
            + "varying vec3 vViewPos;\n"
            + "varying vec3 vNormal;\n"
            + "varying vec3 vLocalPos;\n"
            + "void main() {\n"
            + "    vUv = gl_MultiTexCoord0.xy;\n"
            + "    vLocalPos = gl_Vertex.xyz;\n"
            + "    vec4 vp = gl_ModelViewMatrix * gl_Vertex;\n"
            + "    vViewPos = vp.xyz;\n"
            + "    vNormal = normalize(gl_NormalMatrix * gl_Normal);\n"
            + "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n"
            + "}\n";

    private static final String BODY_FS = "#version 120\n"
            + "uniform sampler2D uDiffuse;\n"
            + "uniform sampler2D uNormal;\n"
            + "uniform float uAmbient;\n"
            + "uniform float uWorldLight;\n"
            + "uniform float uScreenPower;\n"
            + "uniform float uHostile;\n"
            + "uniform float uTime;\n"
            + "varying vec2 vUv;\n"
            + "varying vec3 vViewPos;\n"
            + "varying vec3 vNormal;\n"
            + "varying vec3 vLocalPos;\n"
            + "\n"
            + "float hash21(vec2 p) {\n"
            + "    p = fract(p * vec2(123.34, 456.21));\n"
            + "    p += dot(p, p + 45.32);\n"
            + "    return fract(p.x * p.y);\n"
            + "}\n"
            + "\n"
            + "void main() {\n"
            + "    vec4 albedo = texture2D(uDiffuse, vUv);\n"
            + "    vec3 N = normalize(vNormal);\n"
            + "    if (!gl_FrontFacing) N = -N;\n"
            + "    vec3 V = normalize(-vViewPos);\n"
            + "\n"
            + "    // Касательный базис через dFdx/dFdy\n"
            + "    vec3 dp1 = dFdx(vViewPos);\n"
            + "    vec3 dp2 = dFdy(vViewPos);\n"
            + "    vec2 duv1 = dFdx(vUv);\n"
            + "    vec2 duv2 = dFdy(vUv);\n"
            + "    vec3 dp2perp = cross(dp2, N);\n"
            + "    vec3 dp1perp = cross(N, dp1);\n"
            + "    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;\n"
            + "    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;\n"
            + "    float invmax = inversesqrt(max(dot(T, T), dot(B, B)) + 1e-8);\n"
            + "    T *= invmax;\n"
            + "    B *= invmax;\n"
            + "\n"
            + "    vec3 mapN = texture2D(uNormal, vUv).xyz * 2.0 - 1.0;\n"
            + "    mapN.xy *= 1.15;\n"
            + "    float g1 = hash21(floor(vUv * 1800.0)) - 0.5;\n"
            + "    float g2 = hash21(floor(vUv * 1800.0 + vec2(17.3, 9.1))) - 0.5;\n"
            + "    mapN.xy += vec2(g1, g2) * 0.08;\n"
            + "    vec3 bumpedN = normalize(T * mapN.x + B * mapN.y + N * max(mapN.z, 0.15));\n"
            + "\n"
            + "    // Реалистичное освещение мира: ночью корпус по-настоящему тёмный (lightScale ~ 0.05)\n"
            + "    vec3 Lkey = normalize(vec3(-0.42, 0.70, 0.58));\n"
            + "    vec3 Lfill = normalize(vec3(0.65, 0.18, 0.45));\n"
            + "    float diffKey = max(dot(bumpedN, Lkey), 0.0);\n"
            + "    float diffFill = max(dot(bumpedN, Lfill), 0.0);\n"
            + "    vec3 H = normalize(Lkey + V);\n"
            + "    float spec = pow(max(dot(bumpedN, H), 0.0), 30.0);\n"
            + "    float fresnel = pow(1.0 - max(dot(bumpedN, V), 0.0), 3.0);\n"
            + "\n"
            + "    float cavity = mix(0.84, 1.04, clamp(mapN.z, 0.0, 1.0));\n"
            + "    float grainShade = 1.0 + g1 * 0.045;\n"
            + "    float lightScale = mix(0.055, 1.0, uWorldLight * uWorldLight * 0.4 + uWorldLight * 0.6);\n"
            + "    float amb = mix(0.20, 0.58, uAmbient) * lightScale;\n"
            + "    vec3 lit = albedo.rgb * cavity * grainShade * (amb + (diffKey * 0.64 + diffFill * 0.22) * lightScale);\n"
            + "    lit += vec3(0.95, 0.96, 1.0) * spec * 0.24 * lightScale;\n"
            + "    lit += vec3(0.55, 0.62, 0.68) * fresnel * 0.10 * lightScale;\n"
            + "\n"
            + "    // Мягкий отражённый свет от светящегося экрана на ближайшую рамку и кнопки (особенно красиво ночью!)\n"
            + "    vec3 scrClamped = clamp(vLocalPos, vec3(-0.1546, -0.1814, -0.5126), vec3(0.1519, 0.0365, -0.4560));\n"
            + "    float distScr = length(vLocalPos - scrClamped);\n"
            + "    float frontFace = clamp(dot(bumpedN, V) * 0.8 + 0.25, 0.0, 1.0);\n"
            + "    float scrSpill = exp(-distScr * 30.0) * uScreenPower * frontFace;\n"
            + "    float nightBoost = mix(1.0, 0.40, uWorldLight);\n"
            + "    lit += (albedo.rgb * 0.65 + vec3(0.06, 0.07, 0.075)) * vec3(0.38, 0.43, 0.46) * scrSpill * nightBoost;\n"
            + "\n"
            + "    // Два физических светодиода в левом верхнем углу корпуса ПДА:\n"
            + "    // Верхний — КРАСНЫЙ (враг в радиусе 30 м), нижний — ЗЕЛЁНЫЙ (чисто)\n"
            + "    vec3 redCenter = vec3(-0.1731, 0.0168, -0.5130);\n"
            + "    vec3 grnCenter = vec3(-0.1727, 0.0076, -0.5114);\n"
            + "    bool inRedBox = abs(vLocalPos.x - redCenter.x) < 0.0058\n"
            + "                 && abs(vLocalPos.y - redCenter.y) < 0.0020\n"
            + "                 && abs(vLocalPos.z - redCenter.z) < 0.0045;\n"
            + "    bool inGrnBox = abs(vLocalPos.x - grnCenter.x) < 0.0058\n"
            + "                 && abs(vLocalPos.y - grnCenter.y) < 0.0020\n"
            + "                 && abs(vLocalPos.z - grnCenter.z) < 0.0045;\n"
            + "\n"
            + "    float ledOn = smoothstep(0.15, 0.45, uScreenPower);\n"
            + "    float redActive = uHostile * ledOn;\n"
            + "    float grnActive = (1.0 - uHostile) * ledOn;\n"
            + "    float redPulse = 0.88 + 0.12 * sin(uTime * 6.5);\n"
            + "\n"
            + "    if (inRedBox) {\n"
            + "        vec3 offCol = vec3(0.09, 0.04, 0.04) * max(0.25, lightScale);\n"
            + "        vec3 onCol = vec3(1.0, 0.14, 0.08) * (1.35 * redPulse);\n"
            + "        lit = mix(offCol, onCol, redActive);\n"
            + "    } else if (inGrnBox) {\n"
            + "        vec3 offCol = vec3(0.04, 0.08, 0.05) * max(0.25, lightScale);\n"
            + "        vec3 onCol = vec3(0.16, 1.0, 0.34) * 1.25;\n"
            + "        lit = mix(offCol, onCol, grnActive);\n"
            + "    }\n"
            + "\n"
            + "    // Небольшой живой световой ореол от горящего светодиода на пластик корпуса вокруг него\n"
            + "    float redHalo = exp(-length(vLocalPos - redCenter) * 125.0) * redActive * redPulse;\n"
            + "    float grnHalo = exp(-length(vLocalPos - grnCenter) * 125.0) * grnActive;\n"
            + "    lit += vec3(0.95, 0.14, 0.08) * redHalo * mix(0.45, 0.18, uWorldLight);\n"
            + "    lit += vec3(0.14, 0.95, 0.32) * grnHalo * mix(0.38, 0.15, uWorldLight);\n"
            + "\n"
            + "    gl_FragColor = vec4(clamp(lit, 0.0, 1.0), 1.0);\n"
            + "}\n";

    private static final String SCREEN_FS = "#version 120\n"
            + "uniform sampler2D uScreen;\n"
            + "uniform float uTime;\n"
            + "uniform float uPower;\n"
            + "uniform float uZoom;\n"
            + "uniform float uNoise;\n"
            + "uniform float uGlitch;\n"
            + "uniform float uWorldLight;\n"
            + "varying vec2 vUv;\n"
            + "varying vec3 vViewPos;\n"
            + "varying vec3 vNormal;\n"
            + "\n"
            + "float hash12(vec2 p) {\n"
            + "    vec3 p3 = fract(vec3(p.xyx) * 0.1031);\n"
            + "    p3 += dot(p3, p3.yzx + 33.33);\n"
            + "    return fract((p3.x + p3.y) * p3.z);\n"
            + "}\n"
            + "\n"
            + "void main() {\n"
            + "    vec2 uv = vUv;\n"
            + "    vec3 N = normalize(vNormal);\n"
            + "    if (!gl_FrontFacing) N = -N;\n"
            + "    vec3 V = normalize(-vViewPos);\n"
            + "\n"
            + "    // 1. Полноценный многослойный глитч и электромагнитные помехи по всему экрану (пси, радиация, выброс)\n"
            + "    vec2 sampleUv = uv;\n"
            + "    float burstStrength = 0.0;\n"
            + "    float syncBar = 0.0;\n"
            + "    float flickerGain = 1.0;\n"
            + "    if (uGlitch > 0.005) {\n"
            + "        // Бегущая волна помех на весь экран (плавно прокатывается сверху вниз)\n"
            + "        float rollWave = sin(uv.y * 6.28318 * 1.4 - uTime * 3.6) * 0.5 + 0.5;\n"
            + "        float wavePulse = 0.65 + 0.35 * sin(uTime * 5.3) * sin(uTime * 1.9 + 0.7);\n"
            + "        float g = uGlitch * wavePulse;\n"
            + "\n"
            + "        // Два масштаба разрывов: крупные блоки (14) + тонкие строки (44), покрывают весь экран ровно\n"
            + "        float tCoarse = mod(floor(uTime * 11.0), 512.0);\n"
            + "        float tFine = mod(floor(uTime * 22.0), 512.0);\n"
            + "        float blk = floor(uv.y * 14.0);\n"
            + "        float lin = floor(uv.y * 44.0);\n"
            + "\n"
            + "        float blkRnd = hash12(vec2(blk, tCoarse));\n"
            + "        float linRnd = hash12(vec2(lin + 71.0, tFine));\n"
            + "        float blkMask = step(1.0 - g * 0.52, blkRnd);\n"
            + "        float linMask = step(1.0 - g * 0.62, linRnd);\n"
            + "\n"
            + "        float blkShift = (hash12(vec2(blk + 19.0, tCoarse)) - 0.5) * 0.055 * g * blkMask;\n"
            + "        float linShift = (hash12(vec2(lin + 37.0, tFine)) - 0.5) * 0.028 * g * linMask;\n"
            + "        float jitterX = sin(uv.y * 90.0 + uTime * 31.0) * 0.0045 * g * (0.4 + 0.6 * rollWave);\n"
            + "        float jitterY = (hash12(vec2(3.0, tCoarse)) - 0.5) * 0.008 * g * g * blkMask;\n"
            + "\n"
            + "        sampleUv = vec2(clamp(uv.x + blkShift + linShift + jitterX, 0.0, 1.0), clamp(uv.y + jitterY, 0.0, 1.0));\n"
            + "        burstStrength = clamp(g * (0.35 + 0.40 * blkMask + 0.25 * linMask), 0.0, 1.0);\n"
            + "\n"
            + "        // Бегущая тёмная полоса рассинхронизации развёртки по всей ширине\n"
            + "        float barPos = fract(uTime * 0.42);\n"
            + "        float barDist = min(abs(uv.y - barPos), 1.0 - abs(uv.y - barPos));\n"
            + "        syncBar = (1.0 - smoothstep(0.0, 0.14, barDist)) * g;\n"
            + "        flickerGain = 1.0 - 0.16 * g * hash12(vec2(11.0, tFine));\n"
            + "    }\n"
            + "\n"
            + "    float ca = (0.0032 * uGlitch + 0.011 * burstStrength);\n"
            + "    vec3 col;\n"
            + "    if (ca > 0.0002) {\n"
            + "        col.r = texture2D(uScreen, vec2(clamp(sampleUv.x + ca, 0.0, 1.0), sampleUv.y)).r;\n"
            + "        col.g = texture2D(uScreen, sampleUv).g;\n"
            + "        col.b = texture2D(uScreen, vec2(clamp(sampleUv.x - ca, 0.0, 1.0), sampleUv.y)).b;\n"
            + "    } else {\n"
            + "        col = texture2D(uScreen, sampleUv).rgb;\n"
            + "    }\n"
            + "    if (uGlitch > 0.005) {\n"
            + "        col *= flickerGain;\n"
            + "        // Тёмная полоса рассинхрона + лёгкий цветовой перекос в полосах разрыва\n"
            + "        col = mix(col, col * vec3(1.18, 0.86, 0.82), burstStrength * 0.35);\n"
            + "        col *= (1.0 - syncBar * 0.34);\n"
            + "    }\n"
            + "\n"
            + "    // 2. Ощущение светящегося экрана с собственной ЖК-подсветкой (особенно выразительно ночью)\n"
            + "    vec2 centered = uv - vec2(0.5);\n"
            + "    float radial = dot(centered, centered);\n"
            + "    // Тонкая подсветка матрицы: чуть теплее/ярче в центре, естественное затухание по краям\n"
            + "    float backlight = 1.08 - radial * 0.24;\n"
            + "    // Лёгкий внутренний ореол подсветки самой панели ЖК (экран светится сам по себе)\n"
            + "    vec3 panelGlow = vec3(0.022, 0.026, 0.029) * (1.0 - radial * 0.55) * mix(1.35, 0.65, uWorldLight);\n"
            + "    // Мягкий контрастный подъём светлых элементов (букв, золотых акцентов)\n"
            + "    float luma = dot(col, vec3(0.299, 0.587, 0.114));\n"
            + "    col = col * backlight + col * smoothstep(0.35, 0.95, luma) * 0.16 + panelGlow;\n"
            + "\n"
            + "    // 3. Тончайшая физическая ЖК-матрица и тень утопленной рамки\n"
            + "    float scan = 0.986 + 0.014 * sin(uv.y * 530.0 * 6.28318);\n"
            + "    float subpx = 0.992 + 0.008 * sin(uv.x * 768.0 * 6.28318);\n"
            + "    col *= mix(1.0, scan * subpx, mix(0.40, 0.80, uZoom));\n"
            + "    float edgeDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));\n"
            + "    float bezelShadow = smoothstep(0.0, 0.020, edgeDist);\n"
            + "    col *= mix(0.72, 1.0, bezelShadow);\n"
            + "\n"
            + "    // 4. Радиошум при помехах\n"
            + "    if (uNoise > 0.01) {\n"
            + "        float tSnow = mod(floor(uTime * 24.0), 512.0);\n"
            + "        float snow = (hash12(floor(uv * vec2(420.0, 290.0)) + vec2(tSnow * 17.0, tSnow * 31.0)) - 0.5);\n"
            + "        col += vec3(0.82, 0.86, 0.88) * snow * uNoise * 0.30;\n"
            + "    }\n"
            + "\n"
            + "    // 5. Плавное включение подсветки экрана (без зелёной полосы)\n"
            + "    col *= uPower;\n"
            + "\n"
            + "    // 6. Живое защитное стекло: мягкий блик и френель (ночью почти незаметны, чтобы не засвечивать тёмный экран)\n"
            + "    float ndotv = clamp(dot(N, V), 0.0, 1.0);\n"
            + "    float fresnel = pow(1.0 - ndotv, 2.8);\n"
            + "    vec3 Lglass = normalize(vec3(-0.32, 0.62, 0.71));\n"
            + "    vec3 Hglass = normalize(Lglass + V);\n"
            + "    float specGlass = pow(max(dot(N, Hglass), 0.0), 42.0);\n"
            + "    float diagCoord = (uv.x * 0.85 + uv.y * 0.55) + V.x * 0.45 - V.y * 0.35;\n"
            + "    float streak = smoothstep(0.62, 0.76, diagCoord) * (1.0 - smoothstep(0.76, 0.94, diagCoord));\n"
            + "    float smudge = hash12(floor(uv * vec2(180.0, 125.0))) * 0.35 + 0.65;\n"
            + "    float envBright = mix(0.12, 1.0, uWorldLight);\n"
            + "    float glassAmt = (fresnel * 0.13 + specGlass * 0.09 + streak * 0.045) * envBright * smudge;\n"
            + "    glassAmt *= mix(1.0, 0.62, uZoom);\n"
            + "    col += vec3(0.78, 0.86, 0.90) * glassAmt;\n"
            + "\n"
            + "    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);\n"
            + "}\n";

    private static boolean initialized;
    private static int bodyProgram;
    private static int bodyUDiffuse = -1;
    private static int bodyUNormal = -1;
    private static int bodyUAmbient = -1;
    private static int bodyUWorldLight = -1;
    private static int bodyUScreenPower = -1;
    private static int bodyUHostile = -1;
    private static int bodyUTime = -1;

    private static int screenProgram;
    private static int screenUScreen = -1;
    private static int screenUTime = -1;
    private static int screenUPower = -1;
    private static int screenUZoom = -1;
    private static int screenUNoise = -1;
    private static int screenUGlitch = -1;
    private static int screenUWorldLight = -1;

    private static boolean normalMipmapped;
    private static final long START_NANOS = System.nanoTime();

    private PdaShaders() {
    }

    private static void ensureCompiled() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            ContextCapabilities caps = GLContext.getCapabilities();
            if (!caps.OpenGL20) {
                LOG.warn("PdaShaders: OpenGL 2.0 unavailable, PDA shaders disabled.");
                return;
            }
            bodyProgram = linkProgram("pda_body", COMMON_VS, BODY_FS);
            if (bodyProgram != 0) {
                bodyUDiffuse = GL20.glGetUniformLocation(bodyProgram, "uDiffuse");
                bodyUNormal = GL20.glGetUniformLocation(bodyProgram, "uNormal");
                bodyUAmbient = GL20.glGetUniformLocation(bodyProgram, "uAmbient");
                bodyUWorldLight = GL20.glGetUniformLocation(bodyProgram, "uWorldLight");
                bodyUScreenPower = GL20.glGetUniformLocation(bodyProgram, "uScreenPower");
                bodyUHostile = GL20.glGetUniformLocation(bodyProgram, "uHostile");
                bodyUTime = GL20.glGetUniformLocation(bodyProgram, "uTime");
            }
            screenProgram = linkProgram("pda_screen", COMMON_VS, SCREEN_FS);
            if (screenProgram != 0) {
                screenUScreen = GL20.glGetUniformLocation(screenProgram, "uScreen");
                screenUTime = GL20.glGetUniformLocation(screenProgram, "uTime");
                screenUPower = GL20.glGetUniformLocation(screenProgram, "uPower");
                screenUZoom = GL20.glGetUniformLocation(screenProgram, "uZoom");
                screenUNoise = GL20.glGetUniformLocation(screenProgram, "uNoise");
                screenUGlitch = GL20.glGetUniformLocation(screenProgram, "uGlitch");
                screenUWorldLight = GL20.glGetUniformLocation(screenProgram, "uWorldLight");
            }
        } catch (Throwable t) {
            LOG.warn("PdaShaders init failed, falling back to fixed pipeline", t);
            bodyProgram = 0;
            screenProgram = 0;
        }
    }

    /** Включает шейдер корпуса ПДА с normal-картой, отсветом экрана и живыми светодиодами. */
    public static boolean beginBody(float ambient, float worldLight, float screenPower, boolean hostileNearby) {
        if (!ModConfig.pda.shaders) {
            return false;
        }
        ensureCompiled();
        if (bodyProgram == 0) {
            return false;
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        Minecraft.getMinecraft().getTextureManager().bindTexture(BODY_NORMAL_TEX);
        if (!normalMipmapped) {
            normalMipmapped = true;
            try {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, -0.75F);
                if (GLContext.getCapabilities().GL_EXT_texture_filter_anisotropic) {
                    float max = GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT);
                    float want = Math.min(max, ModConfig.weapon.anisotropy);
                    if (want > 1.0F) {
                        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, want);
                    }
                }
            } catch (Throwable ignored) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            }
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        float time = (float) (((System.nanoTime() - START_NANOS) * 1e-9) % 3600.0);
        GL20.glUseProgram(bodyProgram);
        if (bodyUDiffuse >= 0) GL20.glUniform1i(bodyUDiffuse, 0);
        if (bodyUNormal >= 0) GL20.glUniform1i(bodyUNormal, 2);
        if (bodyUAmbient >= 0) GL20.glUniform1f(bodyUAmbient, ambient);
        if (bodyUWorldLight >= 0) GL20.glUniform1f(bodyUWorldLight, worldLight);
        if (bodyUScreenPower >= 0) GL20.glUniform1f(bodyUScreenPower, screenPower);
        if (bodyUHostile >= 0) GL20.glUniform1f(bodyUHostile, hostileNearby ? 1.0F : 0.0F);
        if (bodyUTime >= 0) GL20.glUniform1f(bodyUTime, time);
        return true;
    }

    /** Включает шейдер 3D-экрана ПДА (текстура FBO должна быть на GL_TEXTURE0). */
    public static boolean beginScreen(float power, float zoomBlend, float worldLight, PdaInterference.State interference) {
        if (!ModConfig.pda.shaders) {
            return false;
        }
        ensureCompiled();
        if (screenProgram == 0) {
            return false;
        }
        float time = (float) (((System.nanoTime() - START_NANOS) * 1e-9) % 3600.0);
        GL20.glUseProgram(screenProgram);
        if (screenUScreen >= 0) GL20.glUniform1i(screenUScreen, 0);
        if (screenUTime >= 0) GL20.glUniform1f(screenUTime, time);
        if (screenUPower >= 0) GL20.glUniform1f(screenUPower, power);
        if (screenUZoom >= 0) GL20.glUniform1f(screenUZoom, zoomBlend);
        if (screenUNoise >= 0) GL20.glUniform1f(screenUNoise, interference != null ? interference.staticNoise : 0.0F);
        if (screenUGlitch >= 0) GL20.glUniform1f(screenUGlitch, interference != null ? interference.glitch : 0.0F);
        if (screenUWorldLight >= 0) GL20.glUniform1f(screenUWorldLight, worldLight);
        return true;
    }

    public static void end() {
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    private static int linkProgram(String label, String vsSrc, String fsSrc) {
        int vs = compile(label + ".vert", GL20.GL_VERTEX_SHADER, vsSrc);
        int fs = compile(label + ".frag", GL20.GL_FRAGMENT_SHADER, fsSrc);
        if (vs == 0 || fs == 0) {
            if (vs != 0) GL20.glDeleteShader(vs);
            if (fs != 0) GL20.glDeleteShader(fs);
            return 0;
        }
        int prog = GL20.glCreateProgram();
        GL20.glAttachShader(prog, vs);
        GL20.glAttachShader(prog, fs);
        GL20.glLinkProgram(prog);
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            LOG.warn("PdaShaders {} link failed: {}", label, GL20.glGetProgramInfoLog(prog, 1024));
            GL20.glDeleteProgram(prog);
            return 0;
        }
        return prog;
    }

    private static int compile(String label, int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOG.warn("PdaShaders {} compile failed: {}", label, GL20.glGetShaderInfoLog(id, 1024));
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
