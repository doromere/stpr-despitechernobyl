package ru.despitechernobyl.core.weapon;

/**
 * Какие кадры общей дорожки анимации какому действию принадлежат (номера кадров из Blender, обычно 60 в секунду).
 * Это правила (ядро): без Minecraft.
 */
public final class WeaponClips {

    public final double fps;
    /** Любой кадр из покоя: поза оружия в бездействии (затвор вперёд, гильза на месте). */
    public final double idleFrame;
    /** Кадр, где затвор отодвинут: так он стоит после последнего патрона. */
    public final double boltBackFrame;
    public final double reloadStart;
    public final double reloadEnd;
    public final double inspectStart;
    public final double inspectEnd;
    /** Один такт стрельбы (покой, отдача, покой). */
    public final double shotStart;
    public final double shotEnd;
    /** Полёт гильзы после выстрела. */
    public final double casingStart;
    public final double casingEnd;

    public WeaponClips(double fps, double idleFrame, double boltBackFrame, double reloadStart, double reloadEnd,
                       double inspectStart, double inspectEnd, double shotStart, double shotEnd, double casingStart,
                       double casingEnd) {
        if (fps <= 0 || reloadEnd <= reloadStart || inspectEnd <= inspectStart || shotEnd <= shotStart
                || casingEnd <= casingStart) {
            throw new IllegalArgumentException("bad clip ranges");
        }
        this.fps = fps;
        this.idleFrame = idleFrame;
        this.boltBackFrame = boltBackFrame;
        this.reloadStart = reloadStart;
        this.reloadEnd = reloadEnd;
        this.inspectStart = inspectStart;
        this.inspectEnd = inspectEnd;
        this.shotStart = shotStart;
        this.shotEnd = shotEnd;
        this.casingStart = casingStart;
        this.casingEnd = casingEnd;
    }

    public double reloadSeconds() {
        return (reloadEnd - reloadStart) / fps;
    }

    public double inspectSeconds() {
        return (inspectEnd - inspectStart) / fps;
    }

    /** Длительность одного такта стрельбы в записи. */
    public double shotSeconds() {
        return (shotEnd - shotStart) / fps;
    }

    public double casingSeconds() {
        return (casingEnd - casingStart) / fps;
    }
}
