package ru.despitechernobyl.mc.client.emission;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionEvent;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.core.emission.IntroCue;
import ru.despitechernobyl.core.emission.OggDuration;
import ru.despitechernobyl.mc.client.radiation.RadiationLoopSound;
import ru.despitechernobyl.mc.client.sound.UiSounds;
import ru.despitechernobyl.mc.config.ModConfig;
import ru.despitechernobyl.mc.sound.ModSounds;

/**
 * Звуки выброса на клиенте (нарезаны из общей записи автора: tools/cut_emission.py, см. docs/16-sound-guide.md):
 * <ul>
 * <li>вступление {@code emission_intro}: нарастание, которое включается в конце предупреждения 2 так, чтобы закончиться ровно на начале волны
 * (длину файла клиент узнаёт сам, {@link OggDuration}; когда включать, решает {@link IntroCue});</li>
 * <li>удар {@code emission_hit}: на начале волны и на каждый удар выброса, громче и ниже с каждой стадией, под крышей тише;</li>
 * <li>гул волны {@code emission_wave}: играет по кругу всю волну, громче с каждой стадией (55%, 78%, 100%), плавно включается и затихает;</li>
 * <li>гром {@code emission_thunder}: после небесной молнии (три варианта, игра выбирает случайный).</li>
 * </ul>
 * Сирены (предупреждения) и звука конца выброса по решению автора нет: события {@code emission_siren} и {@code emission_end} остаются в коде,
 * но без файла в sounds.json молчат; положите файл с таким именем в art/audio, и они заработают.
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
    /** Вступление в этом выбросе уже решено (включено или пропущено): второй раз не включаем. */
    private static boolean introHandled;
    private static ISound intro;
    /** Длина файла вступления в секундах; -2 ещё не читали, -1 файла нет. */
    private static double introSeconds = -2.0;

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
            case WAVE_START:
                // начало волны: тот же удар, к которому подводит вступление; полная громкость и обычный тон первой стадии
                UiSounds.play(ModSounds.EMISSION_HIT, covered ? HIT_COVERED : 1.0F, HIT_PITCH[0]);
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
            stopIntro(mc);
            introHandled = false;
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        tickIntro(mc, phase);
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

    /**
     * Вступление: в предупреждении 2 ждём, пока до волны останется ровно столько, сколько длится файл, и включаем. Если игрок зашёл слишком поздно
     * или файла нет, пропускаем. Когда выброс кончился или остановлен командой, сбрасываем (и обрываем вступление, если оно ещё звучит).
     */
    private static void tickIntro(Minecraft mc, EmissionPhase phase) {
        if (phase == EmissionPhase.CALM || phase == EmissionPhase.WARNING_1) {
            if (intro != null) {
                stopIntro(mc);
            }
            introHandled = false;
            introSeconds = -2.0;
            return;
        }
        if (phase != EmissionPhase.WARNING_2 || introHandled) {
            return;
        }
        if (introSeconds == -2.0) {
            introSeconds = readIntroSeconds(mc);
        }
        IntroCue.Decision d = IntroCue.decide(ClientEmissionState.secondsLeft(), introSeconds);
        if (d == IntroCue.Decision.WAIT) {
            return;
        }
        introHandled = true;
        if (d == IntroCue.Decision.PLAY && mc.getSoundHandler().getAccessor(ModSounds.EMISSION_INTRO.getSoundName()) != null) {
            float volume = (float) ModConfig.ui.soundVolume;
            if (volume > 0.0F) {
                intro = PositionedSoundRecord.getRecord(ModSounds.EMISSION_INTRO, 1.0F, volume);
                mc.getSoundHandler().playSound(intro);
            }
        }
    }

    private static void stopIntro(Minecraft mc) {
        if (intro != null) {
            mc.getSoundHandler().stopSound(intro);
            intro = null;
        }
    }

    /** Длина файла вступления из ресурсов мода (или другого пакета ресурсов, который его заменил); -1, если файла нет. */
    private static double readIntroSeconds(Minecraft mc) {
        try (InputStream in = mc.getResourceManager().getResource(new ResourceLocation(Reference.MOD_ID, "sounds/emission_intro.ogg")).getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return OggDuration.seconds(out.toByteArray());
        } catch (Exception e) {
            return -1.0;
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
