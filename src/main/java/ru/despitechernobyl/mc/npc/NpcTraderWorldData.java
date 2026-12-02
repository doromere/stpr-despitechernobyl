package ru.despitechernobyl.mc.npc;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.npc.TraderStockState;

/**
 * Хранит привязки профилей, индивидуальные правки товаров/цен в игре и текущие остатки складов NPC в мире.
 */
public class NpcTraderWorldData extends WorldSavedData {

    private static final String DATA_NAME = Reference.MOD_ID + "_npc_traders";

    public static final class Entry {
        private String profileId;
        private TraderProfile customProfile;
        private TraderStockState stock = new TraderStockState();

        public String getProfileId() {
            return profileId;
        }

        public void setProfileId(String profileId) {
            this.profileId = profileId;
        }

        public TraderProfile getCustomProfile() {
            return customProfile;
        }

        public void setCustomProfile(TraderProfile customProfile) {
            this.customProfile = customProfile;
        }

        public TraderStockState getStock() {
            return stock;
        }

        /** Итоговый профиль NPC: либо индивидуально настроенный в игре, либо шаблон из {@code traders.json}. */
        public TraderProfile resolveProfile() {
            if (customProfile != null) {
                return customProfile;
            }
            return profileId == null ? null : TraderCatalog.current().get(profileId);
        }
    }

    private final Map<UUID, Entry> npcs = new LinkedHashMap<>();
    private int emissionCount;

    public NpcTraderWorldData() {
        super(DATA_NAME);
    }

    public NpcTraderWorldData(String name) {
        super(name);
    }

    public static NpcTraderWorldData get(World world) {
        World root = world;
        MinecraftServer server = world.getMinecraftServer();
        if (server != null) {
            World overworld = server.getWorld(0);
            if (overworld != null) {
                root = overworld;
            }
        }
        MapStorage storage = root.getMapStorage();
        NpcTraderWorldData data = (NpcTraderWorldData) storage.getOrLoadData(NpcTraderWorldData.class, DATA_NAME);
        if (data == null) {
            data = new NpcTraderWorldData();
            storage.setData(DATA_NAME, data);
        }
        return data;
    }

    public static void onEmissionEnd(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        NpcTraderWorldData data = get(world);
        data.emissionCount++;
        data.markDirty();
    }

    public int getEmissionCount() {
        return emissionCount;
    }

    public Entry getEntry(UUID npcId) {
        return npcId == null ? null : npcs.get(npcId);
    }

    public Entry getOrCreateEntry(UUID npcId) {
        Entry e = npcs.get(npcId);
        if (e == null) {
            e = new Entry();
            npcs.put(npcId, e);
        }
        return e;
    }

    public void assignProfile(UUID npcId, String profileId, long worldTime) {
        Entry e = getOrCreateEntry(npcId);
        e.setProfileId(profileId);
        e.setCustomProfile(null);
        TraderProfile resolved = e.resolveProfile();
        e.getStock().forceRestock(resolved, worldTime, emissionCount);
        markDirty();
    }

    public void setCustomProfile(UUID npcId, TraderProfile profile, long worldTime, boolean restock) {
        Entry e = getOrCreateEntry(npcId);
        e.setProfileId(profile.getId());
        e.setCustomProfile(profile);
        if (restock) {
            e.getStock().forceRestock(profile, worldTime, emissionCount);
        }
        markDirty();
    }

    public boolean removeEntry(UUID npcId) {
        boolean removed = npcs.remove(npcId) != null;
        if (removed) {
            markDirty();
        }
        return removed;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        npcs.clear();
        emissionCount = nbt.getInteger("emissionCount");
        NBTTagList list = nbt.getTagList("npcs", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            if (!t.hasUniqueId("uuid")) {
                continue;
            }
            UUID id = t.getUniqueId("uuid");
            Entry entry = new Entry();
            if (t.hasKey("profileId")) {
                entry.setProfileId(t.getString("profileId"));
            }
            if (t.hasKey("customProfile")) {
                entry.setCustomProfile(TraderSerializer.fromNbt(t.getCompoundTag("customProfile")));
            }
            long restockTick = t.hasKey("lastRestockTick") ? t.getLong("lastRestockTick") : -1L;
            int restockEm = t.hasKey("lastEmissionCount") ? t.getInteger("lastEmissionCount") : -1;
            Map<Integer, Integer> stocks = new LinkedHashMap<>();
            NBTTagCompound stockTag = t.getCompoundTag("stock");
            for (String key : stockTag.getKeySet()) {
                try {
                    stocks.put(Integer.parseInt(key), stockTag.getInteger(key));
                } catch (NumberFormatException ignored) {
                }
            }
            entry.stock = new TraderStockState(restockTick, restockEm, stocks);
            npcs.put(id, entry);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("emissionCount", emissionCount);
        NBTTagList list = new NBTTagList();
        for (Map.Entry<UUID, Entry> mapEntry : npcs.entrySet()) {
            NBTTagCompound t = new NBTTagCompound();
            t.setUniqueId("uuid", mapEntry.getKey());
            Entry entry = mapEntry.getValue();
            if (entry.getProfileId() != null) {
                t.setString("profileId", entry.getProfileId());
            }
            if (entry.getCustomProfile() != null) {
                t.setTag("customProfile", TraderSerializer.toNbt(entry.getCustomProfile()));
            }
            TraderStockState st = entry.getStock();
            t.setLong("lastRestockTick", st.getLastRestockTick());
            t.setInteger("lastEmissionCount", st.getLastEmissionCount());
            NBTTagCompound stockTag = new NBTTagCompound();
            for (Map.Entry<Integer, Integer> se : st.getRemainingByIndex().entrySet()) {
                stockTag.setInteger(Integer.toString(se.getKey()), se.getValue());
            }
            t.setTag("stock", stockTag);
            list.appendTag(t);
        }
        nbt.setTag("npcs", list);
        return nbt;
    }
}
