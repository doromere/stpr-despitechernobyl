package ru.despitechernobyl.mc.npc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.core.npc.NpcArmorProfile;
import ru.despitechernobyl.core.npc.NpcPreset;
import ru.despitechernobyl.core.npc.NpcRole;
import ru.despitechernobyl.core.npc.NpcStudioData;
import ru.despitechernobyl.core.npc.NpcVisibilityRule;
import ru.despitechernobyl.core.npc.NpcVisualGear;
import ru.despitechernobyl.core.npc.TraderCatalog;
import ru.despitechernobyl.core.npc.TraderProfile;
import ru.despitechernobyl.core.npc.TraderStockState;

/**
 * Хранит привязки профилей, индивидуальные правки товаров/цен в игре, привязку нашей брони/здоровья,
 * слоты 3D-экипировки, правила видимости, пресеты NPC и текущие остатки складов в мире.
 */
public class NpcTraderWorldData extends WorldSavedData {

    private static final String DATA_NAME = Reference.MOD_ID + "_npc_traders";

    public static final class Entry {
        private String profileId;
        private TraderProfile customProfile;
        private NpcArmorProfile armorProfile;
        private NpcVisualGear visualGear;
        private NpcVisibilityRule visibilityRule;
        private boolean waitingEmissionRespawn;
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

        public NpcArmorProfile getArmorProfile() {
            return armorProfile;
        }

        public void setArmorProfile(NpcArmorProfile armorProfile) {
            this.armorProfile = armorProfile;
        }

        public NpcVisualGear getVisualGear() {
            return visualGear;
        }

        public void setVisualGear(NpcVisualGear visualGear) {
            this.visualGear = visualGear;
        }

        public NpcVisibilityRule getVisibilityRule() {
            return visibilityRule == null ? NpcVisibilityRule.ALWAYS : visibilityRule;
        }

        public void setVisibilityRule(NpcVisibilityRule visibilityRule) {
            this.visibilityRule = visibilityRule;
        }

        public boolean isWaitingEmissionRespawn() {
            return waitingEmissionRespawn;
        }

        public void setWaitingEmissionRespawn(boolean waitingEmissionRespawn) {
            this.waitingEmissionRespawn = waitingEmissionRespawn;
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
    private final Map<String, NpcPreset> presets = new LinkedHashMap<>();
    private boolean presetsInitialized;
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
        data.ensureDefaultPresets();
        return data;
    }

    public static void onEmissionEnd(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        NpcTraderWorldData data = get(world);
        data.emissionCount++;
        // Возрождаем NPC, у которых стоит режим «После выброса»
        MinecraftServer server = world.getMinecraftServer();
        if (server != null) {
            for (WorldServer ws : server.worlds) {
                for (Entity e : new ArrayList<>(ws.loadedEntityList)) {
                    if (!NpcTradeService.isCustomNpcEntity(e)) {
                        continue;
                    }
                    Entry entry = data.getEntry(e.getUniqueID());
                    if (entry != null && entry.getArmorProfile() != null
                            && entry.getArmorProfile().getRespawnMode() == NpcArmorProfile.RESPAWN_AFTER_EMISSION
                            && (entry.isWaitingEmissionRespawn() || !e.isEntityAlive())) {
                        CustomNpcReflect.reviveNpc(e, entry.getArmorProfile());
                        entry.setWaitingEmissionRespawn(false);
                    }
                }
            }
        }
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

    public void setArmorProfile(UUID npcId, NpcArmorProfile armorProfile) {
        Entry e = getOrCreateEntry(npcId);
        e.setArmorProfile(armorProfile);
        markDirty();
    }

    public void setVisualGear(UUID npcId, NpcVisualGear gear) {
        Entry e = getOrCreateEntry(npcId);
        e.setVisualGear(gear);
        markDirty();
    }

    public void setVisibilityRule(UUID npcId, NpcVisibilityRule rule) {
        Entry e = getOrCreateEntry(npcId);
        e.setVisibilityRule(rule);
        markDirty();
    }

    public void markWaitingEmissionRespawn(UUID npcId, boolean waiting) {
        Entry e = getEntry(npcId);
        if (e != null) {
            e.setWaitingEmissionRespawn(waiting);
            markDirty();
        }
    }

    public boolean removeEntry(UUID npcId) {
        boolean removed = npcs.remove(npcId) != null;
        if (removed) {
            markDirty();
        }
        return removed;
    }

    /** Возвращает правила видимости всех NPC с нестандартным правилом (для синхронизации клиентам). */
    public Map<UUID, NpcVisibilityRule> collectVisibilityRules() {
        Map<UUID, NpcVisibilityRule> out = new LinkedHashMap<>();
        for (Map.Entry<UUID, Entry> e : npcs.entrySet()) {
            NpcVisibilityRule rule = e.getValue().getVisibilityRule();
            if (!rule.isDefaultAlways()) {
                out.put(e.getKey(), rule);
            }
        }
        return out;
    }

    // --- Пресеты NPC ---

    public List<NpcPreset> listPresets() {
        ensureDefaultPresets();
        return new ArrayList<>(presets.values());
    }

    public void savePreset(NpcPreset preset) {
        ensureDefaultPresets();
        presets.put(preset.getId(), preset);
        markDirty();
    }

    public boolean deletePreset(String presetId) {
        ensureDefaultPresets();
        boolean removed = presets.remove(presetId) != null;
        if (removed) {
            markDirty();
        }
        return removed;
    }

    private void ensureDefaultPresets() {
        if (presetsInitialized) {
            return;
        }
        presetsInitialized = true;
        if (!presets.isEmpty()) {
            return;
        }
        presets.put("stalker_rookie", new NpcPreset("stalker_rookie", "Сталкер-новичок",
                new NpcStudioData.Builder()
                        .name("Сталкер")
                        .role(NpcRole.QUEST_GIVER)
                        .roleLabel("Сталкер")
                        .armor(new NpcArmorProfile.Builder()
                                .maxHealth(40)
                                .armorItemId("despitechernobyl:suit_stalker")
                                .deathBodyMode(NpcArmorProfile.BODY_STAY)
                                .respawnMode(NpcArmorProfile.RESPAWN_AFTER_EMISSION)
                                .build())
                        .build()));
        presets.put("base_guard", new NpcPreset("base_guard", "Охранник базы",
                new NpcStudioData.Builder()
                        .name("Охранник")
                        .role(NpcRole.QUEST_GIVER)
                        .roleLabel("Охрана")
                        .pose(NpcStudioData.POSE_AIM)
                        .armor(new NpcArmorProfile.Builder()
                                .maxHealth(100)
                                .armorItemId("despitechernobyl:suit_hazmat")
                                .armorGrade(3)
                                .extraRuptureResist(15)
                                .deathBodyMode(NpcArmorProfile.BODY_STAY)
                                .respawnMode(NpcArmorProfile.RESPAWN_TIMER)
                                .respawnSeconds(60)
                                .build())
                        .build()));
        presets.put("base_trader_safe", new NpcPreset("base_trader_safe", "Торговец базы (бессм.)",
                new NpcStudioData.Builder()
                        .name("Торговец")
                        .role(NpcRole.TRADER)
                        .roleLabel("Торговец")
                        .armor(new NpcArmorProfile.Builder()
                                .maxHealth(100)
                                .invulnerable(true)
                                .deathBodyMode(NpcArmorProfile.BODY_STAY)
                                .respawnMode(NpcArmorProfile.RESPAWN_NEVER)
                                .build())
                        .build()));
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        npcs.clear();
        presets.clear();
        emissionCount = nbt.getInteger("emissionCount");
        presetsInitialized = nbt.getBoolean("presetsInitialized");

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
            if (t.hasKey("armorProfile")) {
                entry.setArmorProfile(NpcStudioCodec.armorFromNbt(t.getCompoundTag("armorProfile")));
            }
            if (t.hasKey("visualGear")) {
                entry.setVisualGear(NpcStudioCodec.visualGearFromNbt(t.getCompoundTag("visualGear")));
            }
            if (t.hasKey("visibilityRule")) {
                entry.setVisibilityRule(NpcStudioCodec.visibilityFromNbt(t.getCompoundTag("visibilityRule")));
            }
            entry.setWaitingEmissionRespawn(t.getBoolean("waitingEmissionRespawn"));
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

        NBTTagList presetList = nbt.getTagList("presets", 10);
        for (int i = 0; i < presetList.tagCount(); i++) {
            NpcPreset p = NpcStudioCodec.presetFromNbt(presetList.getCompoundTagAt(i));
            presets.put(p.getId(), p);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        nbt.setInteger("emissionCount", emissionCount);
        nbt.setBoolean("presetsInitialized", presetsInitialized);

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
            if (entry.getArmorProfile() != null) {
                t.setTag("armorProfile", NpcStudioCodec.armorToNbt(entry.getArmorProfile()));
            }
            if (entry.getVisualGear() != null) {
                t.setTag("visualGear", NpcStudioCodec.visualGearToNbt(entry.getVisualGear()));
            }
            if (!entry.getVisibilityRule().isDefaultAlways()) {
                t.setTag("visibilityRule", NpcStudioCodec.visibilityToNbt(entry.getVisibilityRule()));
            }
            if (entry.isWaitingEmissionRespawn()) {
                t.setBoolean("waitingEmissionRespawn", true);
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

        NBTTagList presetList = new NBTTagList();
        for (NpcPreset p : presets.values()) {
            presetList.appendTag(NpcStudioCodec.presetToNbt(p));
        }
        nbt.setTag("presets", presetList);
        return nbt;
    }
}
