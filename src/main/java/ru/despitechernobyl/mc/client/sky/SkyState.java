package ru.despitechernobyl.mc.client.sky;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.sky.SkyLook;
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

    static SkyState get() {
        return INSTANCE;
    }

    /** Подхватывает смену названия неба в настройках или командой; если файлов такого неба нет, остаётся прежнее (один раз пишем в журнал). */
    boolean update() {
        String wanted = ModConfig.sky.name == null ? "" : ModConfig.sky.name.trim();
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
