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
 * ничего не пишется). Сейчас озвучен трамплин: удар и свист при подбросе, а рядом с ним в покое раз в 8..14 секунд редкий низкий гул.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
@SideOnly(Side.CLIENT)
public final class AnomalySounds {

    /** Дальше этого расстояния (блоков) гул покоя не включаем: он и так не слышен. */
    private static final double AMBIENT_RANGE = 24.0;
    private static final Random RANDOM = new Random();
    /** Когда (по времени мира, тики) трамплин в {@code pos} в следующий раз гудит. */
    private static final Map<BlockPos, Long> NEXT_AMBIENT = new HashMap<>();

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

    /** Раз в тик: рядом с трамплином в покое иногда звучит низкий гул (у каждого свой случайный ритм). */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || mc.world == null || mc.player == null || mc.isGamePaused()) {
            NEXT_AMBIENT.clear();
            return;
        }
        long now = mc.world.getTotalWorldTime();
        if (now % 5L != 0L) {
            return;
        }
        for (TileEntityAnomaly a : AnomalyRegistry.anomaliesIn(mc.world)) {
            if (a.getKind() != TileEntityAnomaly.Kind.SPRINGBOARD) {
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
                play(ModSounds.ANOMALY_SPRINGBOARD_AMBIENT, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0.9F, 1.0F, 0.05F);
                NEXT_AMBIENT.put(pos.toImmutable(), now + 160L + RANDOM.nextInt(120)); // дальше раз в 8..14 секунд
            }
        }
    }
}
