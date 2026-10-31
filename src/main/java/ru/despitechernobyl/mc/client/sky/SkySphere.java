package ru.despitechernobyl.mc.client.sky;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.sky.SkyLook;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Рисует своё небо вместо ванильного: куб из шести граней вокруг камеры (скайбокс, {@code textures/sky/<имя>_<грань>.png}, их делает
 * {@code tools/prepare_skybox.py} из .dds). Куб медленно вращается, ночью темнеет и синеет, при смене неба плавно переходит к новому. Числа в {@link SkyLook}.
 * Порядок граней и формулы координат текстуры как у кубических карт OpenGL (так же хранятся грани в .dds).
 */
@SideOnly(Side.CLIENT)
final class SkySphere extends IRenderHandler {

    static final String[] FACES = {"px", "nx", "py", "ny", "pz", "nz"};
    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final double INSET = 0.5 / 512.0;
    /** Углы грани в порядке обхода: (sc, tc) в формулах кубической карты. */
    private static final int[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    private static final Map<String, ResourceLocation[]> TEXTURES = new HashMap<>();
    private static final Map<String, float[]> HORIZON = new HashMap<>();

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        SkyState state = SkyState.get();
        double sun = world.getSunBrightnessFactor(partialTicks);
        double bright = SkyLook.brightness(sun, ModConfig.sky.nightBrightness, ModConfig.sky.brightness);
        double[] tint = SkyLook.tint(sun);
        double fade = state.fade();
        GlStateManager.disableFog();
        GlStateManager.disableAlpha();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.pushMatrix();
        GlStateManager.rotate((float) SkyLook.rotationDegrees(world.getTotalWorldTime(), partialTicks, ModConfig.sky.rotationSpeed), 0.0F, 1.0F, 0.0F);
        double far = mc.gameSettings.renderDistanceChunks * 16.0 * Math.sqrt(2.0);
        double half = Math.max(8.0, Math.min(90.0, far / Math.sqrt(3.0) * 0.95)); // углы куба должны попадать в дальнюю плоскость
        float r = (float) (bright * tint[0]);
        float g = (float) (bright * tint[1]);
        float b = (float) (bright * tint[2]);
        if (fade < 1.0 && state.previous() != null) {
            drawCube(mc, state.previous(), half, r, g, b, 1.0F);
            drawCube(mc, state.current(), half, r, g, b, (float) fade);
        } else {
            drawCube(mc, state.current(), half, r, g, b, 1.0F);
        }
        GlStateManager.popMatrix();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.disableBlend();
    }

    private static void drawCube(Minecraft mc, String sky, double h, float r, float g, float b, float a) {
        ResourceLocation[] tex = textures(sky);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        for (int face = 0; face < 6; face++) {
            mc.getTextureManager().bindTexture(tex[face]);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (int[] c : CORNERS) {
                double[] dir = direction(face, c[0], c[1]);
                double[] uv = SkyLook.faceUv(c[0], c[1], INSET);
                buf.pos(dir[0] * h, dir[1] * h, dir[2] * h).tex(uv[0], uv[1]).color(r, g, b, a).endVertex();
            }
            tess.draw();
        }
    }

    /** Направление угла грани по формулам кубической карты OpenGL (sc, tc → x, y, z на единичном кубе). */
    static double[] direction(int face, int sc, int tc) {
        switch (face) {
            case 0:
                return new double[] {1, -tc, -sc};
            case 1:
                return new double[] {-1, -tc, sc};
            case 2:
                return new double[] {sc, 1, tc};
            case 3:
                return new double[] {sc, -1, -tc};
            case 4:
                return new double[] {sc, -tc, 1};
            default:
                return new double[] {-sc, -tc, -1};
        }
    }

    static boolean exists(String sky) {
        Minecraft mc = Minecraft.getMinecraft();
        for (ResourceLocation loc : textures(sky)) {
            try (IResource res = mc.getResourceManager().getResource(loc)) {
                // файл есть
            } catch (Exception e) {
                return false;
            }
        }
        return true;
    }

    private static ResourceLocation[] textures(String sky) {
        ResourceLocation[] t = TEXTURES.get(sky);
        if (t == null) {
            t = new ResourceLocation[6];
            for (int i = 0; i < 6; i++) {
                t[i] = new ResourceLocation(Reference.MOD_ID, "textures/sky/" + sky + "_" + FACES[i] + ".png");
            }
            TEXTURES.put(sky, t);
        }
        return t;
    }

    /** Цвет горизонта неба (RGB 0..1): среднее по нижней части боковых граней, где в файле плотная дымка у земли. Считается один раз на небо. */
    static float[] horizon(String sky) {
        float[] c = HORIZON.get(sky);
        if (c != null) {
            return c;
        }
        double[] sum = new double[3];
        long n = 0;
        ResourceLocation[] tex = textures(sky);
        for (int face : new int[] {0, 1, 4, 5}) {
            try (IResource res = Minecraft.getMinecraft().getResourceManager().getResource(tex[face]); InputStream in = res.getInputStream()) {
                BufferedImage img = ImageIO.read(in);
                for (int y = (int) (img.getHeight() * 0.62); y < (int) (img.getHeight() * 0.92); y++) {
                    for (int x = 0; x < img.getWidth(); x += 4) {
                        int rgb = img.getRGB(x, y);
                        sum[0] += (rgb >> 16) & 255;
                        sum[1] += (rgb >> 8) & 255;
                        sum[2] += rgb & 255;
                        n++;
                    }
                }
            } catch (Exception e) {
                LOG.warn("Sky horizon color for {} is not available: {}", sky, e.toString());
            }
        }
        c = n == 0 ? new float[] {0.45F, 0.47F, 0.52F} : new float[] {(float) (sum[0] / n / 255.0), (float) (sum[1] / n / 255.0), (float) (sum[2] / n / 255.0)};
        HORIZON.put(sky, c);
        return c;
    }
}
