package ru.despitechernobyl.core.itemanim;

/**
 * Какой кадр ролика показать: применение предмета длится {@code useSeconds} (из items.json), а ролик занимает кадры
 * {@code first..last} записи. Ролик растягивается или сжимается под время применения, начало и конец совпадают.
 * Это правила (ядро): без Minecraft.
 */
public final class ItemAnimClip {

    public final double fps;
    public final int first;
    public final int last;

    public ItemAnimClip(double fps, int first, int last) {
        if (fps <= 0 || last <= first || first < 0) {
            throw new IllegalArgumentException("bad clip " + first + ".." + last + " at " + fps + " fps");
        }
        this.fps = fps;
        this.first = first;
        this.last = last;
    }

    /** Длина ролика в записи (при родной скорости), секунды. */
    public double nativeSeconds() {
        return (last - first) / fps;
    }

    /** Кадр по доле выполненного применения 0..1 (за пределами берётся крайний кадр). */
    public double frameAt(double progress) {
        double p = Double.isNaN(progress) ? 0.0 : Math.max(0.0, Math.min(1.0, progress));
        return first + p * (last - first);
    }

    /** Во сколько раз ролик быстрее записи, если применение длится {@code useSeconds} (больше 1: быстрее). */
    public double speedFor(double useSeconds) {
        return useSeconds > 0 ? nativeSeconds() / useSeconds : 1.0;
    }
}
