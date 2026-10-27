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
import ru.despitechernobyl.mc.anomaly.TileEntityWhirl;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Звуки аномалий на клиенте. Звук привязан к месту в мире (затухает с расстоянием, файлы моно), играется на клиенте по тем же сообщениям сервера, что и вид
 * ({@link AnomalyEffects}), поэтому слышен там же, где видно. Общая громкость: настройка {@code ui.soundVolume}. Событие без файла молчит (в журнал
 * ничего не пишется). Озвучены: трамплин (удар и свист при подбросе, рядом в покое раз в 8..14 секунд низкий гул), электра (ровный гул, треск при заряде, удар при разряде) и воронка (ровный гул вокруг, при срабатывании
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

    /** Карусель в {@code pos}: когда (наносекунды часов аномалий) закончилось срабатывание и гул покоя можно возвращать; пока записи нет, гул покоя звучит. */
    private static final Map<BlockPos, Long> WHIRL_QUIET = new HashMap<>();
    /** Звук срабатывания каждой карусели (чтобы плавно приглушить, если игрок убежал и карусель успокоилась). */
    private static final Map<BlockPos, Long> WHIRL_HUSH = new HashMap<>();
    /** Звук срабатывания карусели записан на 10.4 секунды: затягивание плюс кручение (9.5 с по умолчанию) как раз укладываются, затухание идёт на броске. */
    private static final double WHIRL_ACTION_SECONDS = 10.0;

    /** Звук выброса жарки и пара записан на 6.8 секунды: 4 секунды ровно и спад; темп подстраивается под настоящую длительность выброса (в пределах 0.8..1.25). */
    private static final double FRY_BURN_SOUND_SECONDS = 6.77;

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
     * Карусель начала затягивать: играет звук срабатывания (нарастание, кручение, спад). Темп подстраивается под длительность затягивания и кручения
     * из настроек (не сильнее чем на четверть), чтобы спад приходился на бросок. Гул покоя на это время затихает.
     */
    static void whirlPull(BlockPos pos, int pullTicks, int spinTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null || pos.distanceSq(mc.player.getPosition()) > LOOP_RANGE * LOOP_RANGE
                || mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_WHIRL_ACTION.getSoundName()) == null) {
            return;
        }
        double seconds = Math.max(2.0, (pullTicks + spinTicks) / 20.0);
        float pitch = (float) Math.max(0.8, Math.min(1.25, WHIRL_ACTION_SECONDS / seconds));
        BlockPos key = pos.toImmutable();
        WHIRL_HUSH.remove(key);
        WHIRL_QUIET.put(key, System.nanoTime() + (long) (seconds * 1.0e9) + 1_500_000_000L);
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_WHIRL_ACTION, key, 1.0, TileEntityWhirl.class,
                () -> WHIRL_HUSH.containsKey(key) ? 0.0 : 1.3, LOOP_RANGE, false, pitch).instantStart();
        mc.getSoundHandler().playSound(sound);
    }

    /** Карусель успокоилась, никого не схватив (игрок убежал): звук срабатывания плавно стихает, гул покоя возвращается. */
    static void whirlRest(BlockPos pos) {
        BlockPos key = pos.toImmutable();
        WHIRL_HUSH.put(key, System.nanoTime());
        WHIRL_QUIET.put(key, System.nanoTime() + 600_000_000L);
    }

    /** Карусель бросила: звук срабатывания доигрывает свой спад, гул покоя возвращается через пару секунд. */
    static void whirlThrow(BlockPos pos) {
        WHIRL_QUIET.put(pos.toImmutable(), System.nanoTime() + 2_000_000_000L);
    }

    /** Насколько слышен гул покоя карусели: 1 в покое, 0 пока идёт срабатывание. */
    private static double whirlIdleLevel(BlockPos pos) {
        Long until = WHIRL_QUIET.get(pos);
        if (until == null) {
            return 1.0;
        }
        if (System.nanoTime() >= until) {
            WHIRL_QUIET.remove(pos);
            WHIRL_HUSH.remove(pos);
            return 1.0;
        }
        return 0.0;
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
            WHIRL_QUIET.clear();
            WHIRL_HUSH.clear();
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
            if (a.getKind() == TileEntityAnomaly.Kind.WHIRL) {
                ensureWhirlLoop(mc, a);
                continue;
            }
            if (a.getKind() == TileEntityAnomaly.Kind.ELECTRA) {
                ensureElectraLoop(mc, a);
                continue;
            }
            SoundEvent ambient;
            float ambientVolume;
            if (a.getKind() == TileEntityAnomaly.Kind.SPRINGBOARD) {
                ambient = ModSounds.ANOMALY_SPRINGBOARD_AMBIENT;
                ambientVolume = 0.9F;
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
                NEXT_AMBIENT.put(pos.toImmutable(), now + 160L + RANDOM.nextInt(120)); // дальше раз в 8..14 секунд
            }
        }
    }

    /** Включает ровный гул карусели, если игрок рядом (а звука ещё нет); на время срабатывания гул плавно стихает. */
    private static void ensureWhirlLoop(Minecraft mc, TileEntityAnomaly a) {
        BlockPos pos = a.getPos();
        if (pos.distanceSq(mc.player.getPosition()) > LOOP_RANGE * LOOP_RANGE) {
            return;
        }
        AnomalyLoopSound existing = LOOPS.get(pos);
        if (existing != null && !existing.isDonePlaying()) {
            return;
        }
        if (mc.getSoundHandler().getAccessor(ModSounds.ANOMALY_WHIRL_IDLE.getSoundName()) == null) {
            return; // нет файла: тишина
        }
        AnomalyLoopSound sound = new AnomalyLoopSound(ModSounds.ANOMALY_WHIRL_IDLE, pos, 1.0, a.getClass(), () -> 0.8 * whirlIdleLevel(pos), LOOP_RANGE);
        LOOPS.put(pos.toImmutable(), sound);
        mc.getSoundHandler().playSound(sound);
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
