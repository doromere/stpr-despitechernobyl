package ru.despitechernobyl.core.branding;

import java.nio.charset.StandardCharsets;

/**
 * Чистое формирование бинарных фреймов и JSON-пакетов для локального протокола Discord Rich Presence IPC.
 * Формат фрейма: 4 байта little-endian opcode + 4 байта little-endian длины + UTF-8 JSON.
 */
public final class DiscordIpcFormat {

    public static final int OP_HANDSHAKE = 0;
    public static final int OP_FRAME = 1;
    public static final int OP_CLOSE = 2;

    private DiscordIpcFormat() {
    }

    public static boolean isValidAppId(String appId) {
        if (appId == null) {
            return false;
        }
        String trimmed = appId.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static long parsePidFromRuntimeName(String runtimeName, long fallback) {
        if (runtimeName == null) {
            return fallback;
        }
        int at = runtimeName.indexOf('@');
        if (at <= 0) {
            return fallback;
        }
        try {
            long pid = Long.parseLong(runtimeName.substring(0, at).trim());
            return pid > 0L ? pid : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static String handshakeJson(String appId) {
        return "{\"v\":1,\"client_id\":\"" + escapeJson(appId == null ? "" : appId.trim()) + "\"}";
    }

    public static String activityJson(long pid, String details, long startEpochSeconds,
                                      String largeImageKey, String largeText, String nonce) {
        StringBuilder sb = new StringBuilder(256);
        sb.append("{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":").append(pid).append(",\"activity\":{");
        boolean needComma = false;
        if (details != null && !details.trim().isEmpty()) {
            sb.append("\"details\":\"").append(escapeJson(details.trim())).append('"');
            needComma = true;
        }
        if (startEpochSeconds > 0L) {
            if (needComma) {
                sb.append(',');
            }
            sb.append("\"timestamps\":{\"start\":").append(startEpochSeconds).append('}');
            needComma = true;
        }
        String img = largeImageKey == null ? "" : largeImageKey.trim();
        String txt = largeText == null ? "" : largeText.trim();
        if (!img.isEmpty()) {
            if (needComma) {
                sb.append(',');
            }
            sb.append("\"assets\":{\"large_image\":\"").append(escapeJson(img)).append('"');
            if (!txt.isEmpty()) {
                sb.append(",\"large_text\":\"").append(escapeJson(txt)).append('"');
            }
            sb.append('}');
        }
        sb.append("}},\"nonce\":\"").append(escapeJson(nonce == null ? "1" : nonce)).append("\"}");
        return sb.toString();
    }

    public static byte[] encodeFrame(int opcode, String jsonPayload) {
        byte[] payload = (jsonPayload == null ? "" : jsonPayload).getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[8 + payload.length];
        writeLeInt(out, 0, opcode);
        writeLeInt(out, 4, payload.length);
        System.arraycopy(payload, 0, out, 8, payload.length);
        return out;
    }

    public static int readLeInt(byte[] buf, int offset) {
        return (buf[offset] & 0xFF)
                | ((buf[offset + 1] & 0xFF) << 8)
                | ((buf[offset + 2] & 0xFF) << 16)
                | ((buf[offset + 3] & 0xFF) << 24);
    }

    private static void writeLeInt(byte[] buf, int offset, int v) {
        buf[offset] = (byte) (v & 0xFF);
        buf[offset + 1] = (byte) ((v >>> 8) & 0xFF);
        buf[offset + 2] = (byte) ((v >>> 16) & 0xFF);
        buf[offset + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    public static String escapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        return sb.toString();
    }
}
