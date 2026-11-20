package ru.despitechernobyl.mc.client.weapon;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import ru.despitechernobyl.Reference;

/**
 * Сглаживание краёв оружия и рук (MSAA) только для того, что рисуется вместо руки (оружие, ролики предметов); остальную картинку игра не трогает.
 *
 * Оружие рисуется не прямо в кадр, а в отдельный многовыборочный буфер, потом сжимается (blit) в обычную текстуру и накладывается
 * на кадр. Фон буфера прозрачный, поэтому края оружия получают долю покрытия. Прозрачность текстур (у X-Ray-текстур в альфе лежит
 * не прозрачность, а другая карта) на результат не влияет: альфа считается отдельным проходом по буферу глубины
 * (там, где оружие нарисовано, глубина меньше максимальной).
 * Если видеокарта не умеет или что-то пошло не так, сглаживание выключается само (в журнал пишется причина), оружие рисуется как раньше.
 */
public final class WeaponAntiAlias {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private static int msFbo;
    private static int msColor;
    private static int msDepth;
    private static int resolveFbo;
    private static int resolveTexture;
    private static int width;
    private static int height;
    private static int samples;
    private static int previousFbo;
    private static boolean broken;
    private static boolean active;
    private static final FloatBuffer CLEAR = BufferUtils.createFloatBuffer(16);

    /** Начать рисовать оружие в буфер сглаживания. false: сглаживание не работает, рисовать как обычно (end() вызывать не нужно). */
    public static boolean begin(Minecraft mc, int wantSamples) {
        if (broken || wantSamples < 2) {
            return false;
        }
        try {
            if (!GLContext.getCapabilities().OpenGL30) {
                fail("OpenGL 3.0 not available");
                return false;
            }
            int w = mc.displayWidth;
            int h = mc.displayHeight;
            int max = GL11.glGetInteger(GL30.GL_MAX_SAMPLES);
            int s = Math.min(wantSamples, max);
            if (s < 2) {
                fail("no multisampling (max samples " + max + ")");
                return false;
            }
            if (msFbo == 0 || w != width || h != height || s != samples) {
                release();
                if (!create(w, h, s)) {
                    return false;
                }
            }
            previousFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, msFbo);
            // Цвет очистки игра запоминает сама (GlStateManager) и больше не задаёт, пока туман не сменит цвет. Поэтому прежний цвет
            // читаем у видеокарты и возвращаем сразу после очистки: иначе фон мира (полоса у горизонта, куда ничего не рисуется)
            // остаётся чёрным и мигает мусором. Эту ошибку в первой версии сглаживания нашёл автор.
            CLEAR.clear();
            GL11.glGetFloat(GL11.GL_COLOR_CLEAR_VALUE, CLEAR);
            float cr = CLEAR.get(0), cg = CLEAR.get(1), cb = CLEAR.get(2), ca = CLEAR.get(3);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GlStateManager.clearDepth(1.0D);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glClearColor(cr, cg, cb, ca);
            GlStateManager.colorMask(true, true, true, false); // альфа считается после, по глубине
            active = true;
            return true;
        } catch (Throwable t) {
            fail(t.toString());
            restoreFramebuffer();
            return false;
        }
    }

    /** Закончить: сжать буфер и наложить оружие на кадр. */
    public static void end(Minecraft mc) {
        if (!active) {
            return;
        }
        active = false;
        try {
            // 1. альфа: где оружие нарисовано (глубина меньше предельной), пишем 1
            GlStateManager.colorMask(false, false, false, true);
            GlStateManager.enableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.depthFunc(GL11.GL_GREATER);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.color(0.0F, 0.0F, 0.0F, 1.0F);
            fullScreenQuad(0.998F, false);
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.enableTexture2D();

            // 2. сжатие многовыборочного буфера в обычную текстуру
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, msFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, resolveFbo);
            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        } catch (Throwable t) {
            fail(t.toString());
        } finally {
            restoreFramebuffer();
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
        }
        if (broken) {
            return;
        }
        try {
            // 3. наложение: цвет уже умножен на покрытие (фон был чёрный и прозрачный), поэтому ONE, ONE_MINUS_SRC_ALPHA
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            boolean alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
            GlStateManager.disableAlpha();
            GlStateManager.disableDepth();
            GlStateManager.disableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.bindTexture(resolveTexture);
            fullScreenQuad(0.0F, true);
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            GlStateManager.enableDepth();
            if (alphaTest) {
                GlStateManager.enableAlpha();
            }
        } catch (Throwable t) {
            fail(t.toString());
        }
    }

    private static void restoreFramebuffer() {
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previousFbo);
        } catch (Throwable t) {
            fail(t.toString());
        }
    }

    /** Прямоугольник на весь экран с единичными матрицами. depth это координата z в пространстве экрана (-1..1). */
    private static void fullScreenQuad(float depth, boolean textured) {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GL11.glBegin(GL11.GL_QUADS);
        if (textured) {
            GL11.glTexCoord2f(0.0F, 0.0F);
        }
        GL11.glVertex3f(-1.0F, -1.0F, depth);
        if (textured) {
            GL11.glTexCoord2f(1.0F, 0.0F);
        }
        GL11.glVertex3f(1.0F, -1.0F, depth);
        if (textured) {
            GL11.glTexCoord2f(1.0F, 1.0F);
        }
        GL11.glVertex3f(1.0F, 1.0F, depth);
        if (textured) {
            GL11.glTexCoord2f(0.0F, 1.0F);
        }
        GL11.glVertex3f(-1.0F, 1.0F, depth);
        GL11.glEnd();
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
    }

    private static boolean create(int w, int h, int s) {
        int oldFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int oldRb = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
        int oldTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            msColor = GL30.glGenRenderbuffers();
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, msColor);
            GL30.glRenderbufferStorageMultisample(GL30.GL_RENDERBUFFER, s, GL11.GL_RGBA8, w, h);
            msDepth = GL30.glGenRenderbuffers();
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, msDepth);
            GL30.glRenderbufferStorageMultisample(GL30.GL_RENDERBUFFER, s, GL14.GL_DEPTH_COMPONENT24, w, h);
            msFbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, msFbo);
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_RENDERBUFFER, msColor);
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, msDepth);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                fail("multisample buffer is incomplete");
                return false;
            }
            resolveTexture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, resolveTexture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12ClampToEdge());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12ClampToEdge());
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
            resolveFbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, resolveFbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, resolveTexture, 0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                fail("resolve buffer is incomplete");
                return false;
            }
            width = w;
            height = h;
            samples = s;
            LOG.info("Weapon anti-aliasing: {}x multisampling at {}x{}", s, w, h);
            return true;
        } catch (Throwable t) {
            fail(t.toString());
            return false;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, oldFbo);
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, oldRb);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTex);
        }
    }

    private static int GL12ClampToEdge() {
        return org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
    }

    private static void release() {
        if (msFbo != 0) {
            GL30.glDeleteFramebuffers(msFbo);
        }
        if (resolveFbo != 0) {
            GL30.glDeleteFramebuffers(resolveFbo);
        }
        if (msColor != 0) {
            GL30.glDeleteRenderbuffers(msColor);
        }
        if (msDepth != 0) {
            GL30.glDeleteRenderbuffers(msDepth);
        }
        if (resolveTexture != 0) {
            GL11.glDeleteTextures(resolveTexture);
        }
        msFbo = 0;
        resolveFbo = 0;
        msColor = 0;
        msDepth = 0;
        resolveTexture = 0;
    }

    private static void fail(String reason) {
        if (!broken) {
            broken = true;
            LOG.warn("Weapon anti-aliasing is switched off: {}", reason);
        }
        active = false;
        try {
            release();
        } catch (Throwable ignored) {
            // нечего освобождать
        }
    }

    private WeaponAntiAlias() {
    }
}
