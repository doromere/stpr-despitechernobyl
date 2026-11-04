package ru.despitechernobyl.core.artifact.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 3D-модель артефакта целиком: части, имена текстур и настройки показа (размер в мире, вращение, покачивание, свечение). Данные пишет
 * {@code tools/prepare_artifact_model.py} в {@code assets/despitechernobyl/artifact_models/<имя>.json}, читает клиент ({@code ArtifactModelLoader}).
 * Анимация одна, зацикленная: {@link #frames} кадров с частотой {@link #fps}. Это правила (ядро): без Minecraft.
 */
public final class ArtifactModelData {

    private final String name;
    private final double fps;
    private final int frames;
    private final double scale;
    private final double lift;
    private final double spin;
    private final boolean bob;
    private final boolean glow;
    private final List<String> textures;
    private final List<ArtifactModelPart> parts;
    private final double[] size;
    private final ArtifactFx fx;

    public ArtifactModelData(String name, double fps, int frames, double scale, double lift, double spin, boolean bob, boolean glow,
                             List<String> textures, List<ArtifactModelPart> parts) {
        this(name, fps, frames, scale, lift, spin, bob, glow, textures, parts, new double[] {1.0, 1.0, 1.0}, ArtifactFx.NONE);
    }

    public ArtifactModelData(String name, double fps, int frames, double scale, double lift, double spin, boolean bob, boolean glow,
                             List<String> textures, List<ArtifactModelPart> parts, double[] size, ArtifactFx fx) {
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("model has no parts");
        }
        for (ArtifactModelPart p : parts) {
            if (p.getTexture() < 0 || p.getTexture() >= textures.size()) {
                throw new IllegalArgumentException("texture number out of range: " + p.getTexture());
            }
        }
        this.name = name;
        this.fps = fps > 0.0 ? fps : 30.0;
        this.frames = Math.max(1, frames);
        this.scale = scale > 0.0 ? scale : 0.35;
        this.lift = lift;
        this.spin = spin;
        this.bob = bob;
        this.glow = glow;
        this.textures = Collections.unmodifiableList(new ArrayList<>(textures));
        this.parts = Collections.unmodifiableList(new ArrayList<>(parts));
        if (size == null || size.length != 3) {
            throw new IllegalArgumentException("size must have 3 numbers");
        }
        this.size = new double[] {Math.max(0.01, size[0]), Math.max(0.01, size[1]), Math.max(0.01, size[2])};
        this.fx = fx == null ? ArtifactFx.NONE : fx;
    }

    /** Размеры модели (ширина, высота, глубина) в размерах модели: самая большая сторона 1. Нужны, чтобы поставить эффекты в середину модели. */
    public double[] getSize() {
        return size.clone();
    }

    /** Высота модели в размерах модели. */
    public double getHeight() {
        return size[1];
    }

    /** Эффекты вокруг артефакта (свечение, искры, дуги, прозрачность); пустые, если не заданы. */
    public ArtifactFx getFx() {
        return fx;
    }

    public String getName() {
        return name;
    }

    public double getFps() {
        return fps;
    }

    public int getFrames() {
        return frames;
    }

    /** Размер самой большой стороны модели в мире, блоков. */
    public double getScale() {
        return scale;
    }

    /** На сколько блоков модель поднята над землёй. */
    public double getLift() {
        return lift;
    }

    /** Вращение вокруг вертикали, градусов в секунду (0: не вращается). */
    public double getSpin() {
        return spin;
    }

    public boolean isBob() {
        return bob;
    }

    /** Рисовать без затенения (светится сама). */
    public boolean isGlow() {
        return glow;
    }

    /** Пути текстур внутри {@code textures/}, например {@code artifact_models/porcupine_0.png}. */
    public List<String> getTextures() {
        return textures;
    }

    public List<ArtifactModelPart> getParts() {
        return parts;
    }

    public boolean isAnimated() {
        for (ArtifactModelPart p : parts) {
            if (p.isAnimated()) {
                return true;
            }
        }
        return false;
    }

    /** Номер кадра в момент {@code seconds} от начала (зациклено). */
    public int frameAt(double seconds) {
        if (frames <= 1) {
            return 0;
        }
        long f = (long) Math.floor(seconds * fps);
        return (int) Math.floorMod(f, (long) frames);
    }

    public int triangleCount() {
        int n = 0;
        for (ArtifactModelPart p : parts) {
            n += p.triangleCount();
        }
        return n;
    }
}
