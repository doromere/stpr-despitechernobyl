package ru.despitechernobyl.core.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DialogCameraMathTest {

    @Test
    public void frameLeftShiftsViewRightSoTargetSitsLeft() {
        // Игрок в начале координат смотрит на +Z, NPC стоит строго по центру в (0, 1.5, 3)
        DialogCameraMath.Framing f = DialogCameraMath.frameLeft(0, 1.5, 0, 0, 1.5, 3.0, 14.5F);
        assertEquals(14.5F, f.yaw, 0.01F);
        assertEquals(0.0F, f.pitch, 0.01F);
        assertEquals(3.0F, f.distance, 0.01F);
    }

    @Test
    public void lerpAngleTakesShortestPathAcross180() {
        assertEquals(-175.0F, DialogCameraMath.wrapDegrees(DialogCameraMath.lerpAngle(170.0F, -160.0F, 0.5F)), 0.01F);
        assertEquals(0.0F, DialogCameraMath.smoothstep(0.0F), 0.001F);
        assertEquals(0.5F, DialogCameraMath.smoothstep(0.5F), 0.001F);
        assertEquals(1.0F, DialogCameraMath.smoothstep(1.0F), 0.001F);
        assertTrue(DialogCameraMath.faceYaw(0, 0, 0, 5) == 0.0F);
        assertEquals(54.0F, DialogCameraMath.targetFovForDistance(1.0F), 0.01F);
        assertEquals(DialogCameraMath.DEFAULT_TARGET_FOV, DialogCameraMath.targetFovForDistance(3.0F), 0.01F);
    }
}
