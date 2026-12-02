package ru.despitechernobyl.mc.client.branding;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.Display;
import ru.despitechernobyl.Reference;

/**
 * Устанавливает заголовок окна и иконку игры (16×16 и 32×32) в Windows / LWJGL.
 */
@SideOnly(Side.CLIENT)
public final class WindowBranding {

    public static final String GAME_TITLE = "STPR: Despite Chernobyl";

    private static final String ICON_16 = "/assets/" + Reference.MOD_ID + "/icons/icon_16.png";
    private static final String ICON_32 = "/assets/" + Reference.MOD_ID + "/icons/icon_32.png";
    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);

    private WindowBranding() {
    }

    public static void applyTitle() {
        try {
            if (Display.isCreated()) {
                Display.setTitle(GAME_TITLE);
            }
        } catch (Throwable t) {
            LOG.debug("Failed to update window title", t);
        }
    }

    public static void apply() {
        applyTitle();
        try {
            if (!Display.isCreated()) {
                return;
            }
            ByteBuffer b16 = loadIcon(ICON_16);
            ByteBuffer b32 = loadIcon(ICON_32);
            if (b16 != null && b32 != null) {
                Display.setIcon(new ByteBuffer[]{b16, b32});
            } else if (b32 != null) {
                Display.setIcon(new ByteBuffer[]{b32});
            }
        } catch (Throwable t) {
            LOG.warn("Failed to set custom window icon", t);
        }
    }

    private static ByteBuffer loadIcon(String resourcePath) throws IOException {
        try (InputStream in = WindowBranding.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                LOG.warn("Window icon resource not found: {}", resourcePath);
                return null;
            }
            BufferedImage image = ImageIO.read(in);
            if (image == null) {
                return null;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
            ByteBuffer buffer = ByteBuffer.allocateDirect(pixels.length * 4);
            for (int argb : pixels) {
                buffer.put((byte) ((argb >> 16) & 0xFF));
                buffer.put((byte) ((argb >> 8) & 0xFF));
                buffer.put((byte) (argb & 0xFF));
                buffer.put((byte) ((argb >> 24) & 0xFF));
            }
            buffer.flip();
            return buffer;
        }
    }
}
