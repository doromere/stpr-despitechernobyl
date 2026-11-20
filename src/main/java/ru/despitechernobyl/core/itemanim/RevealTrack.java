package ru.despitechernobyl.core.itemanim;

/**
 * Сетка, которая появляется по граням (модификатор Build в Blender: бинт наматывается на руку). Треугольники части уже
 * отсортированы по порядку появления, а здесь на каждый кадр записи хранится, сколько первых треугольников видно.
 * Между кадрами берётся меньший (кадр Blender целый: грань видна, когда кадр наступил). Это правила (ядро): без Minecraft.
 */
public final class RevealTrack {

    private final int[] visible;

    public RevealTrack(int[] visible) {
        if (visible.length == 0) {
            throw new IllegalArgumentException("reveal track needs at least one frame");
        }
        for (int i = 0; i < visible.length; i++) {
            if (visible[i] < 0) {
                throw new IllegalArgumentException("negative triangle count at frame " + i);
            }
        }
        this.visible = visible.clone();
    }

    /** Сколько первых треугольников видно на кадре {@code frame} (дробный кадр округляется вниз, за краями берётся крайний). */
    public int visibleTriangles(double frame) {
        if (Double.isNaN(frame) || frame <= 0) {
            return visible[0];
        }
        int i = (int) Math.floor(frame);
        return visible[Math.min(i, visible.length - 1)];
    }

    public int frameCount() {
        return visible.length;
    }

    /** Наибольшее число видимых треугольников за весь ролик. */
    public int maxVisible() {
        int max = 0;
        for (int v : visible) {
            max = Math.max(max, v);
        }
        return max;
    }
}
