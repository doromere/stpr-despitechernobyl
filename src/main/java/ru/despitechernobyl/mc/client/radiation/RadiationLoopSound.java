package ru.despitechernobyl.mc.client.radiation;

import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.core.radiation.RadiationAmbience;
import ru.despitechernobyl.mc.config.ModConfig;

/** Зацикленный фоновый звук радиации (не привязан к месту, слышен везде одинаково). Громкость плавно идёт к желаемой. */
@SideOnly(Side.CLIENT)
public class RadiationLoopSound extends MovingSound {

    private static final double RISE_SECONDS = 0.6;
    private static final double FALL_SECONDS = 1.2;
    private static final double TICK_SECONDS = 0.05;

    private double level; // «логическая» громкость 0..1 до умножения на общую настройку
    private double target;
    private boolean stopping;

    public RadiationLoopSound(SoundEvent event, double startTarget) {
        super(event, SoundCategory.PLAYERS);
        this.repeat = true;
        this.repeatDelay = 0;
        this.attenuationType = ISound.AttenuationType.NONE;
        this.target = startTarget;
        this.volume = 0.01F; // не ноль: Minecraft не запускает звук с нулевой громкостью
    }

    public void setTarget(double newTarget) {
        this.target = newTarget;
    }

    /** Затихнуть и завершиться. */
    public void fadeOutAndStop() {
        stopping = true;
        target = 0.0;
    }

    public double getLevel() {
        return level;
    }

    @Override
    public void update() {
        level = RadiationAmbience.fade(level, target, TICK_SECONDS, RISE_SECONDS, FALL_SECONDS);
        this.volume = (float) Math.max(0.0001, level * ModConfig.ui.soundVolume); // не ноль, иначе игра перестаёт обновлять звук
        if (stopping && level <= 0.0) {
            this.donePlaying = true;
        }
    }
}
