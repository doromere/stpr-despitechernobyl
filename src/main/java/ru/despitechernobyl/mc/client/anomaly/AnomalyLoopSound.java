package ru.despitechernobyl.mc.client.anomaly;

import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.entity.Entity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;

/**
 * Зацикленный звук аномалии, привязанный к месту в мире (затухает с расстоянием). Громкость каждый тик берётся из {@code level} (0..1 до общей настройки
 * {@code ui.soundVolume}) и плавно идёт к ней, поэтому изменения (воронка сработала, затихло) не щёлкают. Сам завершается, когда блок аномалии пропал,
 * сменился или игрок ушёл дальше {@code range} блоков.
 */
@SideOnly(Side.CLIENT)
final class AnomalyLoopSound extends MovingSound {

    private final BlockPos pos;
    private final Class<? extends TileEntityAnomaly> tileClass;
    private final DoubleSupplier level;
    private final double range;
    private double current;
    /** Первый тик сразу берёт нужную громкость, без плавного нарастания (звук срабатывания, который не должен опаздывать за картинкой). */
    private boolean instantStart;
    private boolean started;

    AnomalyLoopSound(SoundEvent event, BlockPos pos, double height, Class<? extends TileEntityAnomaly> tileClass, DoubleSupplier level, double range) {
        this(event, pos, height, tileClass, level, range, true, 1.0F);
    }

    /** Звук без плавного нарастания громкости в начале (остальные изменения громкости по-прежнему плавные). */
    AnomalyLoopSound instantStart() {
        this.instantStart = true;
        return this;
    }

    /** То же, но можно играть один раз ({@code repeat = false}, звук срабатывания, который можно плавно приглушить через {@code level}) и менять темп. */
    AnomalyLoopSound(SoundEvent event, BlockPos pos, double height, Class<? extends TileEntityAnomaly> tileClass, DoubleSupplier level, double range,
                     boolean repeat, float pitch) {
        super(event, SoundCategory.AMBIENT);
        this.pos = pos.toImmutable();
        this.tileClass = tileClass;
        this.level = level;
        this.range = range;
        this.repeat = repeat;
        this.pitch = pitch;
        this.repeatDelay = 0;
        this.attenuationType = ISound.AttenuationType.LINEAR;
        this.xPosF = pos.getX() + 0.5F;
        this.yPosF = (float) (pos.getY() + height);
        this.zPosF = pos.getZ() + 0.5F;
        this.volume = 0.01F; // не ноль: игра не запускает звук с нулевой громкостью
    }

    @Override
    public void update() {
        Minecraft mc = Minecraft.getMinecraft();
        Entity player = mc.player;
        if (mc.world == null || player == null || !tileClass.isInstance(mc.world.getTileEntity(pos)) || player.getDistanceSqToCenter(pos) > range * range) {
            this.donePlaying = true;
            return;
        }
        double target = Math.max(0.0, level.getAsDouble());
        if (instantStart && !started) {
            current = target;
        }
        started = true;
        current += (target - current) * 0.15; // плавно: за пол-секунды почти доходит
        this.volume = (float) Math.max(0.0001, current * ModConfig.ui.soundVolume);
    }
}
