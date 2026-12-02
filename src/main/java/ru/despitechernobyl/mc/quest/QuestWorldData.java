package ru.despitechernobyl.mc.quest;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.quest.AreaPoint;

/**
 * Мировые переопределения квестовых точек (/dc quest setpoint) и изменённый в визуальном редакторе каталог квестов/диалогов.
 */
public class QuestWorldData extends WorldSavedData {

    private static final String DATA_NAME = Reference.MOD_ID + "_quests";
    private final Map<String, AreaPoint> pointOverrides = new LinkedHashMap<>();
    private String customCatalogJson = "";

    public QuestWorldData() {
        super(DATA_NAME);
    }

    public QuestWorldData(String name) {
        super(name);
    }

    public static QuestWorldData get(World world) {
        MapStorage storage = world.getMapStorage();
        QuestWorldData data = (QuestWorldData) storage.getOrLoadData(QuestWorldData.class, DATA_NAME);
        if (data == null) {
            data = new QuestWorldData();
            storage.setData(DATA_NAME, data);
        }
        return data;
    }

    public Map<String, AreaPoint> getPointOverrides() {
        return Collections.unmodifiableMap(pointOverrides);
    }

    public void setPoint(String questId, int stageIdx, int objIdx, AreaPoint point) {
        String key = AreaPoint.pointKey(questId, stageIdx, objIdx);
        if (point == null) {
            pointOverrides.remove(key);
        } else {
            pointOverrides.put(key, point);
        }
        markDirty();
    }

    public boolean hasCustomCatalog() {
        return customCatalogJson != null && !customCatalogJson.trim().isEmpty();
    }

    public String getCustomCatalogJson() {
        return customCatalogJson;
    }

    public void setCustomCatalogJson(String json) {
        this.customCatalogJson = json == null ? "" : json;
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        pointOverrides.clear();
        NBTTagCompound pts = nbt.getCompoundTag("pointOverrides");
        for (String key : pts.getKeySet()) {
            NBTTagCompound pt = pts.getCompoundTag(key);
            pointOverrides.put(key, new AreaPoint(
                    pt.getInteger("dim"),
                    pt.getDouble("x"),
                    pt.getDouble("y"),
                    pt.getDouble("z"),
                    pt.hasKey("r") ? pt.getDouble("r") : 6.0
            ));
        }
        if (nbt.hasKey("customCatalogUtf8")) {
            customCatalogJson = new String(nbt.getByteArray("customCatalogUtf8"), StandardCharsets.UTF_8);
        } else if (nbt.hasKey("customCatalogJson")) {
            customCatalogJson = nbt.getString("customCatalogJson");
        } else {
            customCatalogJson = "";
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        NBTTagCompound pts = new NBTTagCompound();
        for (Map.Entry<String, AreaPoint> e : pointOverrides.entrySet()) {
            AreaPoint p = e.getValue();
            NBTTagCompound pt = new NBTTagCompound();
            pt.setInteger("dim", p.getDimension());
            pt.setDouble("x", p.getX());
            pt.setDouble("y", p.getY());
            pt.setDouble("z", p.getZ());
            pt.setDouble("r", p.getRadius());
            pts.setTag(e.getKey(), pt);
        }
        compound.setTag("pointOverrides", pts);
        if (hasCustomCatalog()) {
            compound.setByteArray("customCatalogUtf8", customCatalogJson.getBytes(StandardCharsets.UTF_8));
        }
        return compound;
    }
}
