package ru.despitechernobyl.mc.client.emission;

import net.minecraft.client.Minecraft;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.mc.client.radiation.RadiationLoopSound;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Звуки выброса на клиенте (сейчас в игре заглушки, настоящие запишет автор: положить файлы в art/audio и запустить tools/prepare_sound.py,
 * см. docs/16-sound-guide.md):
 * <ul>
 * <li>сирена: в предупреждении 1 один раз, в предупреждении 2 сразу и дальше каждые 15 секунд, пока не началась волна;</li>
 * <li>гул волны: играет по кругу всю волну, громче с каждой стадией (55%, 78%, 100%), плавно включается и затихает;</li>
 * <li>удар на каждый удар выброса: громче и ниже с каждой стадией, под крышей тише;</li>
 * <li>конец: затихающий звук, когда выброс закончился.</li>
 * </ul>
 * Выключается настройкой {@code ui.emissionSound}; общая громкость {@code ui.soundVolume}.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionSounds {

    private static final double[] WAVE_LEVEL = {0.55, 0.78, 1.0};
    private static final float[] HIT_VOLUME = {0.7F, 0.85F, 1.0F};
    private static final float[] HIT_PITCH = {1.0F, 0.9F, 0.8F};
    private static final float HIT_COVERED = 0.7F;
    private static final double SIREN_REPEAT_SECONDS = 15.0;

    private static RadiationLoopSound wave;
    private static double nextSiren;

    private EmissionSounds() {
    }

    /** Звук по событию выброса от сервера. */
    static void onEvent(EmissionEvent.Type type, int stage, boolean covered) {
        if (!ModConfig.ui.emissionSound) {
            return;
        }
        int s = Math.max(1, Math.min(3, stage)) - 1;
        switch (type) {
            case WARNING_1:
                UiSounds.play(ModSounds.EMISSION_SIREN, 0.8F, 1.0F);
                return;
            case WARNING_2:
                UiSounds.play(ModSounds.EMISSION_SIREN, 1.0F, 1.15F);
                nextSiren = SIREN_REPEAT_SECONDS;
                return;
            case PULSE:
                UiSounds.play(ModSounds.EMISSION_HIT, HIT_VOLUME[s] * (covered ? HIT_COVERED : 1.0F), HIT_PITCH[s]);
                return;
            case END:
                UiSounds.play(ModSounds.EMISSION_END, 0.9F, 1.0F);
                return;
            default:
                return;
        }
    }

    /** Раскат грома после небесной молнии: {@code volume} 0..1 по близости молнии, тон слегка случайный. */
    static void thunder(float volume) {
        if (!ModConfig.ui.emissionSound) {
            return;
        }
        UiSounds.play(ModSounds.EMISSION_THUNDER, volume, 0.85F + 0.25F * (float) Math.random());
    }

    /** Играет ли сейчас гул волны. Для проверок. */
    public static boolean isWavePlaying() {
        return wave != null;
    }

    /** Текущая громкость гула волны (0..1 до общей настройки). Для проверок. */
    public static double getWaveLevel() {
        return wave == null ? 0.0 : wave.getLevel();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || !ModConfig.ui.emissionSound) {
            stopWave();
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        // сирена в предупреждении 2 повторяется, пока волна не началась
        if (phase == EmissionPhase.WARNING_2) {
            nextSiren -= 0.05;
            if (nextSiren <= 0.0) {
                nextSiren = SIREN_REPEAT_SECONDS;
                UiSounds.play(ModSounds.EMISSION_SIREN, 1.0F, 1.15F);
            }
        }
        if (phase == EmissionPhase.WAVE) {
            double target = WAVE_LEVEL[Math.max(1, Math.min(3, ClientEmissionState.getStage())) - 1];
            if (wave == null) {
                if (mc.getSoundHandler().getAccessor(ModSounds.EMISSION_WAVE.getSoundName()) == null) {
                    return; // звука нет в sounds.json: молчим, а не пишем в журнал
                }
                wave = new RadiationLoopSound(ModSounds.EMISSION_WAVE, target);
                wave.setFade(1.2, 1.5);
                mc.getSoundHandler().playSound(wave);
            }
            wave.setTarget(target);
        } else {
            stopWave();
        }
    }

    private static void stopWave() {
        if (wave != null) {
            wave.setFade(1.2, 1.5);
            wave.fadeOutAndStop();
            wave = null;
        }
    }
}
