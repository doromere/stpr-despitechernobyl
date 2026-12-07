package ru.despitechernobyl.core.scene;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

import static org.junit.Assert.*;

public class ScenePlaybackTest {

    @Test
    public void inDialogSceneIncludesReturnBlendAndNoLetterbox() {
        SceneShot shot1 = new SceneShot.Builder()
                .type(SceneShotType.LOOK_AT_NPC)
                .durationSeconds(2.5)
                .targetNpcId("trader_sidor")
                .fov(55.0F)
                .speaker("Проводник")
                .subtitle("Вон наш торговец — загляни к нему.")
                .build();
        SceneShot shot2 = new SceneShot.Builder()
                .type(SceneShotType.LOOK_AT_POINT)
                .durationSeconds(2.0)
                .target(10.0, 65.0, -4.0)
                .fov(62.0F)
                .build();
        SceneDefinition scene = new SceneDefinition.Builder("base_intro")
                .title("Знакомство с базой")
                .mode(SceneMode.IN_DIALOG)
                .letterbox(true)
                .fadeInSeconds(0.5F)
                .fadeOutSeconds(0.5F)
                .returnBlendSeconds(1.0F)
                .addShot(shot1)
                .addShot(shot2)
                .build();

        assertEquals(5.5, scene.totalDurationSeconds(), 0.001);

        ScenePlaybackMath.Sample s0 = ScenePlaybackMath.sample(scene, 0.0);
        assertEquals(0, s0.shotIndex);
        assertFalse(s0.returning);
        assertFalse(s0.finished);
        assertEquals(1.0F, s0.fadeAlpha, 0.001F);
        assertEquals(0.0F, s0.letterboxFactor, 0.001F);

        ScenePlaybackMath.Sample sMid = ScenePlaybackMath.sample(scene, 3.5);
        assertEquals(1, sMid.shotIndex);
        assertEquals(0.5F, sMid.shotProgress, 0.01F);
        assertFalse(sMid.returning);
        assertEquals(0.0F, sMid.fadeAlpha, 0.001F);

        ScenePlaybackMath.Sample sRet = ScenePlaybackMath.sample(scene, 5.0);
        assertTrue(sRet.returning);
        assertEquals(0.5F, sRet.returnProgress, 0.01F);
        assertFalse(sRet.finished);

        ScenePlaybackMath.Sample sEnd = ScenePlaybackMath.sample(scene, 5.5);
        assertTrue(sEnd.finished);
    }

    @Test
    public void fullscreenSceneHasLetterboxAndNoReturnBlend() {
        SceneShot fly1 = new SceneShot.Builder()
                .type(SceneShotType.FLY_POINT)
                .durationSeconds(3.0)
                .camera(0.0, 70.0, 0.0, 90.0F, 10.0F)
                .fov(68.0F)
                .soundId("despitechernobyl:ui_open")
                .build();
        SceneShot fly2 = new SceneShot.Builder()
                .type(SceneShotType.FLY_POINT)
                .durationSeconds(3.0)
                .camera(20.0, 74.0, 10.0, 120.0F, 5.0F)
                .fov(60.0F)
                .build();
        SceneDefinition scene = new SceneDefinition.Builder("camp_flyover")
                .mode(SceneMode.FULLSCREEN)
                .letterbox(true)
                .fadeInSeconds(0.4F)
                .fadeOutSeconds(0.4F)
                .returnBlendSeconds(1.5F) // игнорируется для FULLSCREEN
                .addShot(fly1)
                .addShot(fly2)
                .build();

        assertEquals(6.0, scene.totalDurationSeconds(), 0.001);

        ScenePlaybackMath.Sample mid = ScenePlaybackMath.sample(scene, 3.0);
        assertEquals(1, mid.shotIndex);
        assertFalse(mid.returning);
        assertEquals(1.0F, mid.letterboxFactor, 0.001F);
        assertEquals(0.0F, mid.fadeAlpha, 0.001F);

        ScenePlaybackMath.Sample nearEnd = ScenePlaybackMath.sample(scene, 5.9);
        assertTrue(nearEnd.fadeAlpha > 0.5F);
        assertTrue(nearEnd.letterboxFactor < 1.0F);
    }

    @Test
    public void emptySceneFinishesImmediately() {
        SceneDefinition empty = new SceneDefinition.Builder("empty")
                .build();
        assertEquals(0.0, empty.totalDurationSeconds(), 0.001);
        ScenePlaybackMath.Sample s = ScenePlaybackMath.sample(empty, 0.0);
        assertTrue(s.finished);
    }

    @Test
    public void angleHelpersTakeShortestArcAndMatchMinecraftAxes() {
        assertEquals(0.0F, ScenePlaybackMath.lerpAngle(350.0F, 10.0F, 0.5F) % 360.0F, 0.01F);
        assertEquals(180.0F, Math.abs(ScenePlaybackMath.lerpAngle(170.0F, -170.0F, 0.5F)), 0.01F);

        // В Minecraft: +Z -> yaw 0, -X -> yaw 90, -Z -> yaw +-180, +X -> yaw -90
        assertEquals(0.0F, ScenePlaybackMath.lookAtYaw(0, 0, 0, 10), 0.01F);
        assertEquals(90.0F, ScenePlaybackMath.lookAtYaw(0, 0, -10, 0), 0.01F);
        assertEquals(-90.0F, ScenePlaybackMath.lookAtYaw(0, 0, 10, 0), 0.01F);

        // Взгляд вверх -> отрицательный pitch, вниз -> положительный
        assertTrue(ScenePlaybackMath.lookAtPitch(0, 0, 0, 0, 10, 10) < -40.0F);
        assertTrue(ScenePlaybackMath.lookAtPitch(0, 0, 0, 0, -10, 10) > 40.0F);
    }
}
