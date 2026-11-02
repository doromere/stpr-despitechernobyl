package ru.despitechernobyl.mc.client.emission;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.core.emission.SkyLightning;
import ru.despitechernobyl.core.emission.StormRules;

/**
 * Буря выброса на клиенте: сила бури (плавно идёт к цели по этапу), «дыхание» неба, небесные молнии-деревья (когда бьют и как выглядят),
 * вспышки и провалы во тьму после них, отложенный гром. Числа и формы в ядре ({@link StormRules}, {@link SkyLightning}), здесь время и случайность.
 * Молнии у каждого игрока свои и случайные (это атмосфера, не события сервера); удар выброса от сервера даёт залп молний сразу ({@link #burst}).
 * Рисуют результат {@link EmissionSkyDome} (небо и молнии) и {@link EmissionEffects} (цвет мира, вспышки, затемнение).
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Side.CLIENT)
public final class EmissionStorm {

    /** Одна молния (дерево из нитей) и её возраст. */
    static final class Strike {
        final List<SkyLightning.Bolt> bolts;
        final double[] top;
        final boolean burst;
        /** Очаг света в туче без ветвистой молнии (нитей нет): небо мерцает изнутри, но мир почти не вспыхивает. */
        final boolean sheet;
        double age;
        /** Построенные один раз вершины нитей для рисования ({@link SkyBoltDraw}); форма молнии за её жизнь не меняется. */
        Object boltCache;

        Strike(List<SkyLightning.Bolt> bolts, double[] top, boolean burst, boolean sheet) {
            this.bolts = bolts;
            this.top = top;
            this.burst = burst;
            this.sheet = sheet;
        }

        double brightness() {
            if (sheet) {
                return StormRules.strikeBrightness(age * 1.35) * SHEET_BRIGHTNESS;
            }
            return StormRules.strikeBrightness(age) * (burst ? 1.0 : 0.75);
        }
    }

    private static final double INTENSITY_SMOOTHING_SECONDS = 2.5;
    private static final double[] NO_SPOT = {0.0, 0.0, 0.0, 0.0};
    /** Яркость очага в туче (у ветвистой молнии до 1). */
    private static final double SHEET_BRIGHTNESS = 0.42;
    /** Какую долю очаг даёт в вспышку мира (туман, цвет земли): совсем немного. */
    private static final double SHEET_WORLD_SHARE = 0.25;

    private static final Random RANDOM = new Random();
    private static final List<Strike> STRIKES = new ArrayList<>();
    /** Ожидающий гром: {секунд до звука, громкость 0..1}. */
    private static final List<double[]> THUNDER = new ArrayList<>();

    private static double intensity;
    private static double clock;
    private static double nextStrike = 4.0;
    private static double sinceStrike = 99.0;
    private static double nextSheet = 2.0;
    private static long lastNanos = -1L;

    private EmissionStorm() {
    }

    /** Сила бури 0..1 (плавная). */
    static double intensity() {
        return intensity;
    }

    /** Время бури, секунд (для движения туч и дыхания). */
    static double clock() {
        return clock;
    }

    /** Дыхание неба 0..1: медленно туда-обратно, чем выше стадия, тем чаще. */
    static double breath() {
        return StormRules.breath(clock, StormRules.breathPeriod(ClientEmissionState.getPhase(), ClientEmissionState.getStage()));
    }

    static List<Strike> strikes() {
        return STRIKES;
    }

    /** Блеск всех молний сейчас 0..1 для неба (шейдер подсвечивает тучи). */
    static double skyFlash() {
        double best = 0.0;
        for (Strike s : STRIKES) {
            best = Math.max(best, s.brightness() * (s.sheet ? SHEET_WORLD_SHARE : 1.0));
        }
        return best;
    }

    /** Вспышка на весь экран от далёких молний (слабая: основную даёт удар выброса), 0..1. */
    static double screenFlash() {
        double best = 0.0;
        for (Strike s : STRIKES) {
            best = Math.max(best, s.brightness() * (s.burst || s.sheet ? 0.0 : 0.30));
        }
        return best;
    }

    /** Насколько мир сейчас «провалился во тьму» после вспышки, 0..1. */
    static double blackout() {
        return StormRules.blackout(sinceStrike) * (0.35 + 0.65 * intensity);
    }

    /** Направление и сила светящегося места в туче (молния или очаг внутри): {x, y, z, сила}, или нули. Настоящие молнии идут раньше очагов. */
    static double[] spot(int index) {
        int n = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (Strike s : STRIKES) {
                if (s.sheet != (pass == 1)) {
                    continue;
                }
                double b = s.brightness();
                if (b < 0.02) {
                    continue;
                }
                if (n == index) {
                    return new double[] {s.top[0], s.top[1], s.top[2], b};
                }
                n++;
            }
        }
        return NO_SPOT;
    }

    /** Залп молний на удар выброса: больше молний, шире по небу. */
    public static void burst(int stage) {
        int count = StormRules.burstBolts(stage);
        for (int i = 0; i < count; i++) {
            spawn(true, i, count);
        }
        schedule();
    }

    private static void schedule() {
        EmissionPhase phase = ClientEmissionState.getPhase();
        double[] r = StormRules.strikeDelayRange(phase, ClientEmissionState.getStage());
        nextStrike = r[0] < 0.0 ? 4.0 : r[0] + (r[1] - r[0]) * RANDOM.nextDouble();
    }

    /** Новая молния: чаще в той стороне, куда смотрит игрок, иногда и сбоку. {@code index} из {@code total} разводит молнии залпа по небу. */
    private static void spawn(boolean burst, int index, int total) {
        Minecraft mc = Minecraft.getMinecraft();
        double yaw = mc.player == null ? 0.0 : Math.toRadians(mc.player.rotationYaw);
        // направление взгляда: x = -sin(yaw), z = cos(yaw); азимут по формуле неба (0 ось z, растёт к оси x) равен -yaw
        double viewAz = -yaw;
        double spread = Math.toRadians(burst ? 120.0 : 85.0);
        double offset;
        if (burst && total > 1) {
            offset = ((index + 0.5) / total * 2.0 - 1.0) * spread + (RANDOM.nextDouble() - 0.5) * 0.25;
        } else {
            offset = RANDOM.nextDouble() < 0.78 ? (RANDOM.nextDouble() * 2.0 - 1.0) * spread : (RANDOM.nextDouble() * 2.0 - 1.0) * Math.PI;
        }
        double top = Math.toRadians(48.0 + 26.0 * RANDOM.nextDouble());
        double bottom = Math.toRadians(-2.0 + 4.0 * RANDOM.nextDouble());
        double sway = Math.toRadians(5.0 + 9.0 * RANDOM.nextDouble());
        List<SkyLightning.Bolt> bolts = SkyLightning.generate(RANDOM.nextLong(), viewAz + offset, top, bottom, sway, 1.0);
        double[] topDir = SkyLightning.toSphere(viewAz + offset, top, 1.0);
        STRIKES.add(new Strike(bolts, topDir, burst, false));
        sinceStrike = 0.0;
        double delay = StormRules.thunderDelay(RANDOM.nextDouble());
        if (index == 0) { // гром один на залп
            THUNDER.add(new double[] {delay, StormRules.thunderVolume(delay, burst)});
        }
    }

    /** Очаг света внутри тучи в случайном месте неба: без нитей и грома, небо просто мерцает изнутри. */
    private static void spawnSheet() {
        double az = RANDOM.nextDouble() * Math.PI * 2.0;
        double el = Math.toRadians(8.0 + 55.0 * RANDOM.nextDouble());
        STRIKES.add(new Strike(Collections.<SkyLightning.Bolt>emptyList(), SkyLightning.toSphere(az, el, 1.0), false, true));
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos < 0 ? 0.0 : Math.min(0.1, (now - lastNanos) / 1.0e9);
        lastNanos = now;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null) {
            reset();
            return;
        }
        if (mc.isGamePaused()) {
            return;
        }
        EmissionPhase phase = ClientEmissionState.getPhase();
        int stage = ClientEmissionState.getStage();
        double target = StormRules.intensity(phase, stage);
        intensity += (target - intensity) * (1.0 - Math.exp(-dt / INTENSITY_SMOOTHING_SECONDS));
        clock += dt;
        sinceStrike += dt;

        double[] range = StormRules.strikeDelayRange(phase, stage);
        if (range[0] > 0.0) {
            nextStrike -= dt;
            if (nextStrike <= 0.0) {
                int[] n = StormRules.boltsPerStrike(phase, stage);
                int count = n[0] + RANDOM.nextInt(n[1] - n[0] + 1);
                for (int i = 0; i < count; i++) {
                    spawn(false, i, count);
                }
                schedule();
            }
        }
        double[] sheetRange = StormRules.sheetDelayRange(intensity);
        if (sheetRange[0] > 0.0) {
            nextSheet -= dt;
            if (nextSheet <= 0.0) {
                spawnSheet();
                nextSheet = sheetRange[0] + (sheetRange[1] - sheetRange[0]) * RANDOM.nextDouble();
            }
        }
        for (int i = STRIKES.size() - 1; i >= 0; i--) {
            Strike s = STRIKES.get(i);
            s.age += dt;
            if (s.age > StormRules.LIFE_SECONDS * (s.sheet ? 0.74 : 1.0)) {
                STRIKES.remove(i);
            }
        }
        for (int i = THUNDER.size() - 1; i >= 0; i--) {
            double[] t = THUNDER.get(i);
            t[0] -= dt;
            if (t[0] <= 0.0) {
                THUNDER.remove(i);
                EmissionSounds.thunder((float) t[1]);
            }
        }
    }

    static void reset() {
        STRIKES.clear();
        THUNDER.clear();
        intensity = 0.0;
        sinceStrike = 99.0;
        nextSheet = 2.0;
    }
}
