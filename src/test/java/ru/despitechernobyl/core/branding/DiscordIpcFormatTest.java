package ru.despitechernobyl.core.branding;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class DiscordIpcFormatTest {

    @Test
    public void validatesNumericApplicationId() {
        assertTrue(DiscordIpcFormat.isValidAppId("123456789012345678"));
        assertTrue(DiscordIpcFormat.isValidAppId(" 9876543210 "));
        assertFalse(DiscordIpcFormat.isValidAppId(""));
        assertFalse(DiscordIpcFormat.isValidAppId("   "));
        assertFalse(DiscordIpcFormat.isValidAppId("abc123"));
        assertFalse(DiscordIpcFormat.isValidAppId(null));
    }

    @Test
    public void parsesPidFromJvmRuntimeName() {
        assertEquals(42810L, DiscordIpcFormat.parsePidFromRuntimeName("42810@DESKTOP-PC", 1L));
        assertEquals(1L, DiscordIpcFormat.parsePidFromRuntimeName("invalid", 1L));
        assertEquals(1L, DiscordIpcFormat.parsePidFromRuntimeName(null, 1L));
    }

    @Test
    public void encodesLittleEndianFrameAndActivityJson() {
        String json = DiscordIpcFormat.activityJson(
                777L,
                "Разрабатывает",
                1700000000L,
                "game_icon",
                "STPR: Despite Chernobyl",
                "n1");

        assertTrue(json.contains("\"pid\":777"));
        assertTrue(json.contains("\"details\":\"Разрабатывает\""));
        assertTrue(json.contains("\"large_image\":\"game_icon\""));
        assertTrue(json.contains("\"large_text\":\"STPR: Despite Chernobyl\""));

        byte[] frame = DiscordIpcFormat.encodeFrame(DiscordIpcFormat.OP_FRAME, json);
        int payloadLen = json.getBytes(StandardCharsets.UTF_8).length;
        assertEquals(8 + payloadLen, frame.length);
        assertEquals(DiscordIpcFormat.OP_FRAME, DiscordIpcFormat.readLeInt(frame, 0));
        assertEquals(payloadLen, DiscordIpcFormat.readLeInt(frame, 4));
    }
}
