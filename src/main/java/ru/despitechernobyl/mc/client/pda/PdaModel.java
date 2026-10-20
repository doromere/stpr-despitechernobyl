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
    /** Папка текстур внутри assets (для ПДА "textures/pda/"). */
    public final String textureDir;
    /** Несколько камер для просмотра (у тестовой модели оружия); у ПДА пусто. */
    public final List<Camera> cameras;

    /** Именованная камера с полем зрения. */
    public static final class Camera {
        public final String name;
        public final double fovY;
        public final RigidTrack track;

        public Camera(String name, double fovY, RigidTrack track) {
            this.name = name;
            this.fovY = fovY;
            this.track = track;
        }
    }

    public PdaModel(double fps, int frames, double holdFrame, RigidTrack camera, double cameraFovY, List<PdaPart> parts) {
        this(fps, frames, holdFrame, camera, cameraFovY, parts, "textures/pda/", java.util.Collections.<Camera>emptyList());
    }

    public PdaModel(double fps, int frames, double holdFrame, RigidTrack camera, double cameraFovY, List<PdaPart> parts,
                    String textureDir, List<Camera> cameras) {
        this.fps = fps;
        this.frames = frames;
        this.holdFrame = holdFrame;
        this.camera = camera;
        this.cameraFovY = cameraFovY;
        this.parts = parts;
        this.textureDir = textureDir;
        this.cameras = cameras;
    }
}
