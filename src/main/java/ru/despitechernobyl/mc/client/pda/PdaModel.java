package ru.despitechernobyl.mc.client.pda;

import java.util.List;
import ru.despitechernobyl.core.pda.PdaPart;
import ru.despitechernobyl.core.pda.RigidTrack;

/** Загруженная сцена ПДА: объекты (руки и ПДА), камера и параметры воспроизведения из pda.json. */
public final class PdaModel {

    public final double fps;
    public final int frames;
    public final double holdFrame;
    /** Камера сцены (положение по кадрам) или null, если в файле её нет. */
    public final RigidTrack camera;
    /** Вертикальное поле зрения камеры из Blender, градусы. */
    public final double cameraFovY;
    public final List<PdaPart> parts;

    public PdaModel(double fps, int frames, double holdFrame, RigidTrack camera, double cameraFovY, List<PdaPart> parts) {
        this.fps = fps;
        this.frames = frames;
        this.holdFrame = holdFrame;
        this.camera = camera;
        this.cameraFovY = cameraFovY;
        this.parts = parts;
    }
}
