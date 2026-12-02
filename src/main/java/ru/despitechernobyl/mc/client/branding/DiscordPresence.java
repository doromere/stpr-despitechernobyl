package ru.despitechernobyl.mc.client.branding;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.branding.DiscordIpcFormat;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Локальный клиент Discord Rich Presence (через Windows Named Pipe \\.\pipe\discord-ipc-0..9)
 * без внешних библиотек: передаёт в запущенный Discord статус разработки, время сессии и ключ иконки.
 */
@SideOnly(Side.CLIENT)
public final class DiscordPresence {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final Object MONITOR = new Object();
    private static final int MAX_PIPE_INDEX = 9;
    private static final int MAX_FRAME_BYTES = 65536;
    private static final long RECONNECT_DELAY_MS = 15000L;
    private static final long POLL_DELAY_MS = 5000L;

    private static volatile boolean started;
    private static volatile boolean running = true;
    private static volatile boolean missingIdLogged;

    private static RandomAccessFile pipe;
    private static String connectedAppId = "";
    private static String lastActivityKey = "";
    private static long startEpochSeconds;

    private DiscordPresence() {
    }

    public static void start() {
        synchronized (MONITOR) {
            if (started) {
                return;
            }
            started = true;
            startEpochSeconds = System.currentTimeMillis() / 1000L;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(DiscordPresence::shutdown, "DC-Discord-Shutdown"));
        Thread worker = new Thread(DiscordPresence::loop, "DC-Discord-IPC");
        worker.setDaemon(true);
        worker.start();
    }

    public static void requestRefresh() {
        synchronized (MONITOR) {
            MONITOR.notifyAll();
        }
    }

    public static void shutdown() {
        running = false;
        closePipeQuietly();
        requestRefresh();
    }

    private static void loop() {
        if (!isWindows()) {
            return;
        }
        while (running) {
            try {
                tickOnce();
            } catch (Throwable t) {
                LOG.debug("Discord IPC tick failed", t);
                closePipeQuietly();
            }
            synchronized (MONITOR) {
                if (!running) {
                    break;
                }
                long waitMs = pipe == null ? RECONNECT_DELAY_MS : POLL_DELAY_MS;
                try {
                    MONITOR.wait(waitMs);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        closePipeQuietly();
    }

    private static void tickOnce() {
        ModConfig.Discord cfg = ModConfig.discord;
        String appId = cfg.applicationId == null ? "" : cfg.applicationId.trim();
        if (!cfg.enabled || !DiscordIpcFormat.isValidAppId(appId)) {
            if (cfg.enabled && !missingIdLogged) {
                missingIdLogged = true;
                LOG.info("Discord Rich Presence ожидает Application ID в config/{}-client.cfg (секция discord).",
                        Reference.MOD_ID);
            }
            closePipeQuietly();
            return;
        }
        missingIdLogged = false;

        if (pipe != null && !appId.equals(connectedAppId)) {
            closePipeQuietly();
        }
        if (pipe == null && !connectPipe(appId)) {
            return;
        }

        String status = cfg.statusText == null ? "" : cfg.statusText.trim();
        String img = cfg.iconAssetKey == null ? "" : cfg.iconAssetKey.trim();
        String tooltip = cfg.iconTooltip == null ? "" : cfg.iconTooltip.trim();
        String key = status + "\0" + img + "\0" + tooltip;
        if (!key.equals(lastActivityKey)) {
            sendActivity(status, img, tooltip);
            lastActivityKey = key;
        }
    }

    private static boolean connectPipe(String appId) {
        for (int i = 0; i <= MAX_PIPE_INDEX; i++) {
            String path = "\\\\.\\pipe\\discord-ipc-" + i;
            RandomAccessFile candidate = null;
            try {
                candidate = new RandomAccessFile(path, "rw");
                byte[] hs = DiscordIpcFormat.encodeFrame(
                        DiscordIpcFormat.OP_HANDSHAKE,
                        DiscordIpcFormat.handshakeJson(appId));
                candidate.write(hs);
                String reply = readFrame(candidate);
                if (reply == null || reply.contains("\"evt\":\"ERROR\"")) {
                    LOG.warn("Discord IPC отклонил Application ID {}: {}", appId, reply);
                    safeClose(candidate);
                    return false;
                }
                pipe = candidate;
                connectedAppId = appId;
                lastActivityKey = "";
                LOG.info("Discord Rich Presence подключён ({})", path);
                return true;
            } catch (IOException ignored) {
                safeClose(candidate);
            }
        }
        return false;
    }

    private static void sendActivity(String status, String largeImage, String largeText) {
        if (pipe == null) {
            return;
        }
        try {
            long pid = DiscordIpcFormat.parsePidFromRuntimeName(
                    ManagementFactory.getRuntimeMXBean().getName(), 1L);
            String json = DiscordIpcFormat.activityJson(
                    pid,
                    status,
                    startEpochSeconds,
                    largeImage,
                    largeText,
                    UUID.randomUUID().toString());
            pipe.write(DiscordIpcFormat.encodeFrame(DiscordIpcFormat.OP_FRAME, json));
            readFrame(pipe);
        } catch (IOException ex) {
            LOG.debug("Discord IPC соединение закрыто, переподключимся позже", ex);
            closePipeQuietly();
        }
    }

    private static String readFrame(RandomAccessFile file) throws IOException {
        byte[] header = new byte[8];
        file.readFully(header);
        int len = DiscordIpcFormat.readLeInt(header, 4);
        if (len < 0 || len > MAX_FRAME_BYTES) {
            throw new IOException("Invalid Discord IPC frame length: " + len);
        }
        byte[] payload = new byte[len];
        file.readFully(payload);
        return new String(payload, StandardCharsets.UTF_8);
    }

    private static void closePipeQuietly() {
        RandomAccessFile current = pipe;
        pipe = null;
        connectedAppId = "";
        lastActivityKey = "";
        safeClose(current);
    }

    private static void safeClose(RandomAccessFile f) {
        if (f != null) {
            try {
                f.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static boolean isWindows() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("win");
    }
}
