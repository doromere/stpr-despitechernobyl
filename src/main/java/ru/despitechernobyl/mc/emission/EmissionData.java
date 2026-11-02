package ru.despitechernobyl.mc.emission;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import org.apache.logging.log4j.LogManager;
import ru.despitechernobyl.core.emission.EmissionClock;
import ru.despitechernobyl.core.emission.EmissionPhase;
import ru.despitechernobyl.core.emission.EmissionSettings;
import ru.despitechernobyl.mc.config.GameplayConfig;

/**
 * Состояние выброса, сохраняемое вместе с миром: включён ли выброс и где сейчас часы ({@link EmissionClock}). Одно на весь мир,
 * лежит в хранилище главного мира (измерение 0). Благодаря сохранению перезапуск сервера не сбрасывает отсчёт покоя.
 * Часы идут только пока включено и сервер работает.
 */
public final class EmissionData extends WorldSavedData {

    public static final String ID = "despitechernobyl_emission";

    private boolean enabled;
    private EmissionClock clock;

    public EmissionData() {
        this(ID);
    }

    public EmissionData(String name) {
        super(name);
        EmissionSettings settings = settingsFromConfig();
        clock = new EmissionClock(settings, settings.calmFor(Math.random()));
    }

    /** Числа выброса из настроек; неверные значения заменяются стандартными (чтобы мир не падал при загрузке). */
    public static EmissionSettings settingsFromConfig() {
        try {
            return GameplayConfig.emission.toSettings();
        } catch (IllegalArgumentException e) {
            LogManager.getLogger().warn("emission: неверные настройки ({}), взяты стандартные", e.getMessage());
            return EmissionSettings.defaults();
        }
    }

    /** Данные выброса главного мира (создаются при первом обращении). */
    public static EmissionData get(World anyWorld) {
        World overworld = anyWorld.getMinecraftServer() == null ? anyWorld : anyWorld.getMinecraftServer().getWorld(0);
        MapStorage storage = overworld.getMapStorage();
        EmissionData data = (EmissionData) storage.getOrLoadData(EmissionData.class, ID);
        if (data == null) {
            data = new EmissionData();
            storage.setData(ID, data);
            data.markDirty();
        }
        return data;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        markDirty();
    }

    public EmissionClock getClock() {
        return clock;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        enabled = tag.getBoolean("enabled");
        int phase = Math.max(0, Math.min(EmissionPhase.values().length - 1, tag.getInteger("phase")));
        clock.restore(EmissionPhase.values()[phase], tag.getDouble("elapsed"), tag.hasKey("calm") ? tag.getDouble("calm") : clock.getCalmLength(),
                tag.getInteger("stage"), tag.getInteger("pulses"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setBoolean("enabled", enabled);
        tag.setInteger("phase", clock.getPhase().ordinal());
        tag.setDouble("elapsed", clock.getElapsed());
        tag.setDouble("calm", clock.getCalmLength());
        tag.setInteger("stage", clock.getStage());
        tag.setInteger("pulses", clock.getPulses());
        return tag;
    }
}
