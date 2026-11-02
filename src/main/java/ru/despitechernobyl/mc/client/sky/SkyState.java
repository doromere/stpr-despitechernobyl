package ru.despitechernobyl.mc.client.sky;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.sky.SkyLook;
import ru.despitechernobyl.mc.client.emission.EmissionSky;
import ru.despitechernobyl.mc.config.ModConfig;

/** Какое небо показываем сейчас и с какого перешли (для плавного перехода). Название берётся из настроек {@code sky.name}. */
@SideOnly(Side.CLIENT)
final class SkyState {

    private static final Logger LOG = LogManager.getLogger(Reference.MOD_ID);
    private static final SkyState INSTANCE = new SkyState();

    private String current;
    private String previous;
    private long changeNanos;
    private String missingReported;
    private static String emissionChecked;
    private static boolean emissionFound;

    static SkyState get() {
        return INSTANCE;
    }

    /** Подхватывает смену названия неба в настройках или командой; если файлов такого неба нет, остаётся прежнее (один раз пишем в журнал). */
    boolean update() {
        String wanted = emissionWanted() ? emissionName() : ModConfig.sky.name == null ? "" : ModConfig.sky.name.trim();
        if (wanted.equals(current)) {
            return current != null;
        }
        if (!SkySphere.exists(wanted)) {
            if (!wanted.equals(missingReported)) {
                missingReported = wanted;
                LOG.warn("Sky '{}' not found (textures/sky/{}_px.png and the other five faces)", wanted, wanted);
            }
            return current != null;
        }
        previous = current;
        current = wanted;
        changeNanos = System.nanoTime();
        return true;
    }

    /** Название неба выброса из настроек (пусто: выключено). */
    static String emissionName() {
        return ModConfig.sky.emissionName == null ? "" : ModConfig.sky.emissionName.trim();
    }

    /** Нужно ли сейчас небо выброса: оно включено в игре (идёт предупреждение 2 или волна, плавно затихает после) и его файлы есть. */
    static boolean emissionWanted() {
        String name = emissionName();
        if (name.isEmpty() || EmissionSky.factor() <= 0.001) {
            return false;
        }
        if (!name.equals(emissionChecked)) { // файлы проверяем один раз на название, а не каждый такт
            emissionChecked = name;
            emissionFound = SkySphere.exists(name);
            if (!emissionFound) {
                LOG.warn("Emission sky '{}' not found (textures/sky/{}_px.png and the other five faces)", name, name);
            }
        }
        return emissionFound;
    }

    /**
     * Во сколько раз темнить небо по каналам (красный, зелёный, синий). Обычное небо: по освещённости мира и настройкам (ночью темнее и синее).
     * Небо выброса: как в файле, а если своё небо выключено, то плавно проявляется и гаснет вместе с {@link EmissionSky#factor()}.
     */
    double[] colorFactor(double sun) {
        if (isEmissionSky()) {
            double k = ModConfig.sky.active ? 1.0 : EmissionSky.factor();
            return new double[] {k, k, k};
        }
        double bright = SkyLook.brightness(sun, ModConfig.sky.nightBrightness, ModConfig.sky.brightness);
        double[] tint = SkyLook.tint(sun);
        return new double[] {bright * tint[0], bright * tint[1], bright * tint[2]};
    }

    /** Показывается ли сейчас небо выброса (а не обычное). */
    boolean isEmissionSky() {
        return current != null && current.equals(emissionName());
    }

    /** Забыть нынешнее небо: следующее включится сразу, без перехода от старого. */
    void reset() {
        current = null;
        previous = null;
    }

    String current() {
        return current;
    }

    /** Небо, с которого идёт переход, или null, если перехода нет. */
    String previous() {
        return previous;
    }

    /** Доля нового неба 0..1 (1 когда переход закончен или его не было). */
    double fade() {
        return previous == null ? 1.0 : SkyLook.fade((System.nanoTime() - changeNanos) / 1.0e9);
    }
}
