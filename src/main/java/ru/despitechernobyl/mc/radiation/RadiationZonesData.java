package ru.despitechernobyl.mc.radiation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.radiation.RadiationZone;

/** Зоны заражения мира (по одному набору на измерение). Сохраняются вместе с миром. */
public class RadiationZonesData extends WorldSavedData {

    private static final String NAME = Reference.MOD_ID + "_radiation_zones";

    /** Зона с номером, по которому её можно удалить командой. */
    public static final class Entry {
        public final int id;
        public final RadiationZone zone;

        Entry(int id, RadiationZone zone) {
            this.id = id;
            this.zone = zone;
        }
    }

    private final List<Entry> zones = new ArrayList<>();
    private int nextId = 1;

    public RadiationZonesData(String name) {
        super(name);
    }

    public static RadiationZonesData get(World world) {
        MapStorage storage = world.getPerWorldStorage();
        RadiationZonesData data = (RadiationZonesData) storage.getOrLoadData(RadiationZonesData.class, NAME);
        if (data == null) {
            data = new RadiationZonesData(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    public int add(double x, double y, double z, double radius, double intensity) {
        int id = nextId++;
        zones.add(new Entry(id, new RadiationZone(x, y, z, radius, intensity)));
        markDirty();
        return id;
    }

    public boolean remove(int id) {
        for (Iterator<Entry> it = zones.iterator(); it.hasNext(); ) {
            if (it.next().id == id) {
                it.remove();
                markDirty();
                return true;
            }
        }
        return false;
    }

    public List<Entry> list() {
        return Collections.unmodifiableList(zones);
    }

    /** Сила излучения в точке: если зоны перекрываются, берётся самая сильная (не сумма). */
    public double intensityAt(double x, double y, double z) {
        double best = 0.0;
        for (Entry e : zones) {
            best = Math.max(best, e.zone.intensityAt(x, y, z));
        }
        return best;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        zones.clear();
        nextId = tag.hasKey("next") ? tag.getInteger("next") : 1;
        NBTTagList list = tag.getTagList("zones", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound z = list.getCompoundTagAt(i);
            try {
                zones.add(new Entry(z.getInteger("id"),
                        new RadiationZone(z.getDouble("x"), z.getDouble("y"), z.getDouble("z"), z.getDouble("r"), z.getDouble("i"))));
            } catch (IllegalArgumentException ignored) {
                // повреждённая запись: пропускаем, остальные зоны сохраняем
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Entry e : zones) {
            NBTTagCompound z = new NBTTagCompound();
            z.setInteger("id", e.id);
            z.setDouble("x", e.zone.getX());
            z.setDouble("y", e.zone.getY());
            z.setDouble("z", e.zone.getZ());
            z.setDouble("r", e.zone.getRadius());
            z.setDouble("i", e.zone.getIntensity());
            list.appendTag(z);
        }
        tag.setTag("zones", list);
        tag.setInteger("next", nextId);
        return tag;
    }
}
