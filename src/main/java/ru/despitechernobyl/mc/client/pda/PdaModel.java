package ru.despitechernobyl.mc.client.pda;

import java.util.List;
import ru.despitechernobyl.core.pda.PdaPart;

/** Загруженная сцена ПДА: объекты (руки и ПДА) и параметры воспроизведения из pda.json. */
public final class PdaModel {

    public final double fps;
    public final int frames;
    public final double holdFrame;
    public final List<PdaPart> parts;

    public PdaModel(double fps, int frames, double holdFrame, List<PdaPart> parts) {
        this.fps = fps;
        this.frames = frames;
        this.holdFrame = holdFrame;
        this.parts = parts;
    }
}
