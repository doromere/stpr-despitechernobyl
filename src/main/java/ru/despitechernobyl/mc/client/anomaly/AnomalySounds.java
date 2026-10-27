package ru.despitechernobyl.mc.client.anomaly;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.anomaly.AnomalyRegistry;
import ru.despitechernobyl.mc.anomaly.TileEntityAnomaly;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Звуки аномалий на клиенте. Звук привязан к месту в мире (затухает с расстоянием, файлы моно), играется на клиенте по тем же сообщениям сервера, что и вид
 * ({@link AnomalyEffects}), поэтому слышен там же, где видно. Общая громкость: настройка {@code ui.soundVolume}. Событие без файла молчит (в журнал
 * ничего не пишется). Озвучены: трамплин (удар и свист при подбросе, рядом в покое раз в 8..14 секунд низкий гул), электра (ровный гул, треск при заряде, удар при разряде), карусель (редкий гул, звук крутки), плазма (гул и разряд при ударе), маятник (длинная волна звука), кисель (бульканье и удар) жгучий пух (удар), пространственный пузырь (гул покоя, перенос, появление) и воронка (ровный гул вокруг, при срабатывании
 * нарастающий звук при заряде и отдельный хлопок строго в момент разряда).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class AnomalySounds {

    /** Дальше этого расстояния (блоков) гул покоя не включаем: он и так не слышен. */
    private static final double AMBIENT_RANGE = 24.0;
    private static final Random RANDOM = new Random();
    /** Когда (по времени мира, тики) трамплин в {@code pos} в следующий раз гудит. */
    private static final Map<BlockPos, Long> NEXT_AMBIENT = new HashMap<>();
    /** Дальше этого расстояния (блоков) зацикленный гул воронки не включаем (слышно примерно до 16..24 блоков). */
    private static final double LOOP_RANGE = 30.0;
    /** Ровный гул воронки: у каждой воронки свой зацикленный звук, пока игрок в пределах {@link #LOOP_RANGE}. */
    private static final Map<BlockPos, AnomalyLoopSound> LOOPS = new HashMap<>();
    /** Звук заряда воронки рассчитан на 2.5 секунды до разряда: при другой зарядке в настройках слегка меняем темп. */
    private static final double VORTEX_CHARGE_SOUND_SECONDS = 2.5;

    /** Звук крутки карусели собран из записи автора: 5.5 секунд до броска ровно, потом спад (всего 7.9 с); темп подстраивается под настоящую длительность кручения (0.8..1.25). */
    private static final double WHIRL_SPIN_SOUND_SECONDS = 5.5;

    /** Звук выброса жарки и пара записан на 6.8 секунды: 4 секунды ровно и спад; темп подстраивается под настоящую длительность выброса (в пределах 0.8..1.25). */
    private static final double FRY_BURN_SOUND_SECONDS = 6.77;

    /** Звук маятника: после обрезки тишины в начале пик громкости на 5.5 секунде записи, при периоде волны 8 секунд это середина второго прохода (волна там быстрее всего). */
    private static final double PENDULUM_SOUND_PEAK_SECONDS = 5.5;
    private static final double PENDULUM_DEFAULT_PERIOD = 8.0;

    /** Удары киселя и пуха приходят каждые полсекунды, а звук длится почти две: чаще раза в секунду на одну аномалию его не запускаем. */
    private static final long HIT_GAP_NANOS = 1_000_000_000L;
    private static final Map<BlockPos, Long> LAST_HIT = new HashMap<>();

    private AnomalySounds() {
    }

    /** Играет звук в точке {@code (x, y, z)}: громкость умножается на общую настройку, высота случайно меняется на {@code pitchSpread}. */
    public static void play(SoundEvent sound, double x, double y, double z, float volume, float pitch, float pitchSpread) {
        Minecraft mc = Minecraft.getMinecraft();
        float v = (float) (volume * ModConfig.ui.soundVolume);
        if (v <= 0.0F || mc.world == null || mc.getSoundHandler().getAccessor(sound.getSoundName()) == null) {
            return; // нет файла для события: тишина
        }
        float p = pitch + (RANDOM.nextFloat() * 2.0F - 1.0F) * pitchSpread;
        mc.getSoundHandler().playSound(new PositionedSoundRecord(sound.getSoundName(), SoundCategory.BLOCKS, v, p, false, 0,
                net.minecraft.client.audio.ISound.AttenuationType.LINEAR, (float) x, (float) y, (float) z));
    }

    /** Трамплин подбросил: удар и свист вместе (чуть разной высоты, чтобы не звучало одинаково). */
    static void springboardLaunch(BlockPos pos) {
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        play(ModSounds.ANOMALY_SPRINGBOARD_LAUNCH, x, y, z, 1.0F, 1.0F, 0.06F);
        play(ModSounds.ANOMALY_SPRINGBOARD_WHOOSH, x, y, z, 0.85F, 1.0F, 0.08F);
    }

    /** Воронка начала заряд: нарастающий гул, который кончается у пика; при другой длительности зарядки темп слегка подстраивается (не сильнее чем на четверть). */
    static void vortexCharge(BlockPos pos) {
        double seconds = Math.max(0.5, ru.despitechernobyl.mc.config.GameplayConfig.anomaly.vortexChargeSeconds);
        float pitch = (float) Math.max(0.8, Math.min(1.25, VORTEX_CHARGE_SOUND_SECONDS / seconds));
        play(ModSounds.ANOMALY_VORTEX_CHARGE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1.4F, pitch, 0.0F);
    }

    /** Воронка схлопнулась: хлопок и спад. Играется по событию разряда, поэтому всегда совпадает с анимацией, что бы ни стояло в настройках. */
    static void vortexDischarge(BlockPos pos) {
        play(ModSounds.ANOMALY_VORTEX_DISCHARGE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1.4F, 1.0F, 0.0F);
    }

    /** Электра начала заряд: короткий треск искр. */
    static void electraCharge(BlockPos pos) {
        play(ModSounds.ANOMALY_ELECTRA_CHARGE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1.0F, 1.0F, 0.04F);
    }

    /** Электра ударила: резкий разряд и затухающий треск (играет строго по событию разряда). */
    static void electraDischarge(BlockPos pos) {
        play(ModSounds.ANOMALY_ELECTRA_DISCHARGE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1.4F, 1.0F, 0.0F);
    }

    /**
     * Карусель схватила тех, кто остался в зоне, и начала крутить: играет звук крутки (нарастание, ровно до броска, потом спад). Во время затягивания
     * звука нет: он включается только тогда, когда персонажа уже начинает крутить.
     */
    static void whirlSpin(BlockPos pos, int spinTicks) {
        double seconds = Math.max(1.0, spinTicks / 20.0);
        float pitch = (float) Math.max(0.8, Math.min(1.25, WHIRL_SPIN_SOUND_SECONDS / seconds));
        play(ModSounds.ANOMALY_WHIRL_ACTION, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1.4F, pitch, 0.0F);
    }

    /**
     * Жарка (или пар) выбросила пламя (струю): рёв на всё время выброса. {@code flameTicks} и {@code fadeTicks} это горение в полную силу и угасание
     * (0 значит «по умолчанию»); {@code pitchBase} чуть повышает тон у пара, чтобы он шипел, а не гудел как огонь.
     */
    static void fryBurn(BlockPos pos, int flameTicks, int fadeTicks, int defaultFlameTicks, int defaultFadeTicks, float pitchBase) {
        double seconds = Math.max(1.0, ((flameTicks > 0 ? flameTicks : defaultFlameTicks) + (fadeTicks > 0 ? fadeTicks : defaultFadeTicks)) / 20.0);
        float pitch = pitchBase * (float) Math.max(0.8, Math.min(1.25, FRY_BURN_SOUND_SECONDS / seconds));
        play(ModSounds.ANOMALY_FRY_BURN, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1.4F, pitch, 0.0F);
    }

    /** Кисель (жёлтый и бирюзовый одинаково) разъел кого-то или растворил болт: короткий удар (не чаще раза в секунду), звук как записан, без смены тона. */
    static void kisselHit(BlockPos pos) {
        hit(ModSounds.ANOMALY_KISSEL_HIT, pos, 1.1F);
    }

    /** Пузырь переносит кого-то (вспышка в шаре); сообщение приходит на каждого перенесённого, поэтому не чаще раза в секунду. */
    static void bubbleDepart(BlockPos pos) {
        hit(ModSounds.ANOMALY_BUBBLE_DEPART, pos, 1.4F);
    }

    /** Перенесённый появился у выхода. */
    static void bubbleArrive(BlockPos pos) {
        hit(ModSounds.ANOMALY_BUBBLE_ARRIVE, pos, 1.4F);
    }

    /** Жгучий пух обжёг: короткий удар (не чаще раза в секунду). */
    static void fuzzTouch(BlockPos pos) {
        hit(ModSounds.ANOMALY_FUZZ_TOUCH, pos, 1.1F);
    }

    private static void hit(SoundEvent sound, BlockPos pos, float volume) {
        long now = System.nanoTime();
        Long last = LAST_HIT.get(pos);
        if (last != null && now - last < HIT_GAP_NANOS) {
            return;
        }
        LAST_HIT.put(pos.toImmutable(), now);
        play(sound, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, volume, 1.0F, 0.0F);
    }

    /** Плазма ударила (по существу или болту): короткий разряд, каждый раз чуть другой высоты. */
    static void plasmaZap(BlockPos pos) {
        play(ModSounds.ANOMALY_PLASMA_ZAP, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1.2F, 1.0F, 0.08F);
    }

    /** Раз в тик: рядом с трамплином в покое иногда звучит низкий гул (у каждого свой случайный ритм). */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (mc.world == null || mc.player == null) {
            NEXT_AMBIENT.clear(); // вышли из мира: забываем расписание и зацикленные звуки (сами завершатся)
            LOOPS.clear();
            LAST_HIT.clear();
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        long now = mc.world.getTotalWorldTime();
        if (now % 5L != 0L) {
            return;
        }
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() == TileEntityAnomaly.Kind.VORTEX) {
                ensureVortexLoop(mc, a);
                continue;
            }
            if (a.getKind() == TileEntityAnomaly.Kind.ELECTRA) {
                ensureElectraLoop(mc, a);
                continue;
            }
            if (a.getKind() == TileEntityAnomaly.Kind.PLASMA) {
                ensurePlasmaLoop(mc, a);
                continue;
            }
            if (a.getKind() == TileEntityAnomaly.Kind.KISSEL) {
                ensureKisselLoop(mc, a);
                continue;
            }
            if (a.getKind() == TileEntityAnomaly.Kind.PENDULUM) {
                pendulumWave(mc, a, now);
                continue;
            }
            SoundEvent ambient;
            float ambientVolume;
            if (a.getKind() == TileEntityAnomaly.Kind.SPRINGBOARD) {
                ambient = ModSounds.ANOMALY_SPRINGBOARD_AMBIENT;
                ambientVolume = 0.9F;
            } else if (a.getKind() == TileEntityAnomaly.Kind.BUBBLE) {
                ambient = ModSounds.ANOMALY_BUBBLE_IDLE;
                ambientVolume = 1.0F;
            } else if (a.getKind() == TileEntityAnomaly.Kind.WHIRL) {
                ambient = ModSounds.ANOMALY_WHIRL_IDLE;
                ambientVolume = 1.0F;
            } else if (a.getKind() == TileEntityAnomaly.Kind.FRY || a.getKind() == TileEntityAnomaly.Kind.STEAM) {
                ambient = ModSounds.ANOMALY_FRY_AMBIENT;
                ambientVolume = 1.5F; // запись очень тихая
            } else {
                continue;
            }
            BlockPos pos = a.getPos();
            if (pos.distanceSq(mc.player.getPosition()) > AMBIENT_RANGE * AMBIENT_RANGE) {
                NEXT_AMBIENT.remove(pos);
                continue;
            }
            Long next = NEXT_AMBIENT.get(pos);
            if (next == null) {
                NEXT_AMBIENT.put(pos.toImmutable(), now + 20L + RANDOM.nextInt(100)); // первый раз через 1..6 секунд
            } else if (now >= next) {
                play(ambient, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ambientVolume, a.getKind() == TileEntityAnomaly.Kind.STEAM ? 1.15F : 1.0F, 0.05F);
                // дальше раз в 8..14 секунд, у карусели и пузыря реже (раз в 20..35 секунд): их гул длинный
                NEXT_AMBIENT.put(pos.toImmutable(), now + (a.getKind() == TileEntityAnomaly.Kind.WHIRL || a.getKind() == TileEntityAnomaly.Kind.BUBBLE ? 400L + RANDOM.nextInt(300) : 160L + RANDOM.nextInt(120)));
            }
        }
    }

    /** Включает ровный гул электры, если игрок рядом (а звука ещё нет); при зарядке гул немного приглушается, чтобы был слышен треск. */
    private static void ensureElectraLoop(Minecraft mc, TileEntityAnomaly a) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > LOOP_RANGE * LOOP_RANGE) {
            return;
        }
        AnomalyLoopSound existing = LOOPS.get(pos);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        if (mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_ELECTRA_IDLE.getSoundName()) == null) {
            return; // нет файла: тишина
        }
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_ELECTRA_IDLE, pos, 0.9, a.getClass(),
                () -> 0.7 * (1.0 - 0.5 * AnomalyEffects.electraCharge(pos)), LOOP_RANGE);
        LOOPS.put(pos.toImmutable(), sound);
        mc.getSoundHandler().playSound(sound);
    }

    /**
     * Маятник: длинное нарастание и спад играют раз в три периода волны и привязаны ко времени мира, поэтому пик громкости приходится на то время, когда
     * волна несётся быстрее всего (три четверти периода), а не «когда придётся». Темп подстраивается под период из настроек (0.8..1.25).
     */
    private static void pendulumWave(Minecraft mc, TileEntityAnomaly a, long now) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > AMBIENT_RANGE * AMBIENT_RANGE) {
            return;
        }
        double period = Math.max(2.0, ru.despitechernobyl.mc.config.GameplayConfig.anomaly.pendulumPeriodSeconds);
        float pitch = (float) Math.max(0.8, Math.min(1.25, PENDULUM_DEFAULT_PERIOD / period));
        // начало звука так, чтобы его пик пришёлся на три четверти периода: старт = 0.75 периода минус время до пика
        double startSeconds = 0.75 * period - PENDULUM_SOUND_PEAK_SECONDS / pitch;
        long cycle = Math.round(3.0 * period * 20.0);
        long offset = Math.round(Math.max(0.0, startSeconds) * 20.0);
        long phase = ((now - offset) % cycle + cycle) % cycle;
        if (phase < 5L) { // ровно одно срабатывание за цикл: этот метод вызывается раз в 5 тиков
            play(ModSounds.ANOMALY_PENDULUM_WAVE, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 1.3F, pitch, 0.0F);
        }
    }

    /** Включает ровное бульканье киселя, если игрок рядом (а звука ещё нет). */
    private static void ensureKisselLoop(Minecraft mc, TileEntityAnomaly a) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > AMBIENT_RANGE * AMBIENT_RANGE) {
            return;
        }
        AnomalyLoopSound existing = LOOPS.get(pos);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        if (mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_KISSEL_IDLE.getSoundName()) == null) {
            return; // нет файла: тишина
        }
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_KISSEL_IDLE, pos, 0.3, a.getClass(), () -> 0.6, AMBIENT_RANGE);
        LOOPS.put(pos.toImmutable(), sound);
        mc.getSoundHandler().playSound(sound);
    }

    /** Включает ровный гул плазмы, если игрок рядом (а звука ещё нет). */
    private static void ensurePlasmaLoop(Minecraft mc, TileEntityAnomaly a) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > LOOP_RANGE * LOOP_RANGE) {
            return;
        }
        AnomalyLoopSound existing = LOOPS.get(pos);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        if (mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_PLASMA_IDLE.getSoundName()) == null) {
            return; // нет файла: тишина
        }
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_PLASMA_IDLE, pos, 0.9, a.getClass(), () -> 0.55, LOOP_RANGE);
        LOOPS.put(pos.toImmutable(), sound);
        mc.getSoundHandler().playSound(sound);
    }

    /** Включает ровный гул воронки, если игрок рядом (а звука ещё нет); при зарядке гул приглушается, чтобы не мешал звуку срабатывания. */
    private static void ensureVortexLoop(Minecraft mc, TileEntityAnomaly a) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > LOOP_RANGE * LOOP_RANGE) {
            return;
        }
        AnomalyLoopSound existing = LOOPS.get(pos);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        if (mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_VORTEX_IDLE.getSoundName()) == null) {
            return; // нет файла: тишина
        }
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_VORTEX_IDLE, pos, 0.9, a.getClass(),
                () -> 0.9 * (1.0 - 0.7 * AnomalyEffects.chargeLevel(pos)), LOOP_RANGE);
        LOOPS.put(pos.toImmutable(), sound);
        mc.getSoundHandler().playSound(sound);
    }
}
