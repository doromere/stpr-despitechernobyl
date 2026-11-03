package ru.despitechernobyl.mc.artifact;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

/**
 * «Партия» артефактов после выброса, сохраняемая вместе с миром: когда она началась и когда закончится (за час до следующего выброса
 * артефакты исчезают), каким аномалиям уже выпал жребий, и какие артефакты ещё ждут своего часа (они появляются не сразу после выброса,
 * а спустя некоторое время). Одна на весь мир, лежит в хранилище главного мира. Правила: {@code core/artifact/}, логика: {@link ArtifactSpawner}.
 */
public final class ArtifactData extends WorldSavedData {

    public static final String ID = "despitechernobyl_artifacts";

    /** Артефакт, который появится в аномалии {@link #pos} (BlockPos.toLong) не раньше тика {@link #due}. */
    public static final class Pending {
        public final long pos;
        public final String artifactId;
        public long due;

        public Pending(long pos, String artifactId, long due) {
            this.pos = pos;
            this.artifactId = artifactId;
            this.due = due;
        }
    }

    private long startTick;
    private long expireTick; // 0: партии нет
    private int assigned;
    private final Set<Long> rolled = new HashSet<>();
    private final List<Pending> pending = new ArrayList<>();

    public ArtifactData() {
        this(ID);
    }

    public ArtifactData(String name) {
        super(name);
    }

    /** Данные главного мира (создаются при первом обращении). */
    public static ArtifactData get(World anyWorld) {
        World overworld = anyWorld.getMinecraftServer() == null ? anyWorld : anyWorld.getMinecraftServer().getWorld(0);
        MapStorage storage = overworld.getMapStorage();
        ArtifactData data = (ArtifactData) storage.getOrLoadData(ArtifactData.class, ID);
        if (data == null) {
            data = new ArtifactData();
            storage.setData(ID, data);
            data.markDirty();
        }
        return data;
    }

    public boolean isActive() {
        return expireTick > 0L;
    }

    public long getStartTick() {
        return startTick;
    }

    public long getExpireTick() {
        return expireTick;
    }

    public int getAssigned() {
        return assigned;
    }

    public Set<Long> getRolled() {
        return rolled;
    }

    public List<Pending> getPending() {
        return pending;
    }

    /** Новая партия: всё старое забывается. */
    public void begin(long start, long expire) {
        startTick = start;
        expireTick = expire;
        assigned = 0;
        rolled.clear();
        pending.clear();
        markDirty();
    }

    /** Партия закончилась (срок вышел или оператор убрал артефакты). */
    public void end() {
        startTick = 0L;
        expireTick = 0L;
        assigned = 0;
        rolled.clear();
        pending.clear();
        markDirty();
    }

    public void addAssigned(int n) {
        assigned += n;
        markDirty();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        startTick = tag.getLong("start");
        expireTick = tag.getLong("expire");
        assigned = tag.getInteger("assigned");
        rolled.clear();
        NBTTagList rolledList = tag.getTagList("rolled", 4); // 4: NBTTagLong
        for (int i = 0; i < rolledList.tagCount(); i++) {
            NBTBase base = rolledList.get(i);
            if (base instanceof NBTTagLong) {
                rolled.add(((NBTTagLong) base).getLong());
            }
        }
        pending.clear();
        NBTTagList pendingList = tag.getTagList("pending", 10); // 10: NBTTagCompound
        for (int i = 0; i < pendingList.tagCount(); i++) {
            NBTTagCompound c = pendingList.getCompoundTagAt(i);
            if (c.hasKey("id")) {
                pending.add(new Pending(c.getLong("pos"), c.getString("id"), c.getLong("due")));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        tag.setLong("start", startTick);
        tag.setLong("expire", expireTick);
        tag.setInteger("assigned", assigned);
        NBTTagList rolledList = new NBTTagList();
        for (long pos : rolled) {
            rolledList.appendTag(new NBTTagLong(pos));
        }
        tag.setTag("rolled", rolledList);
        NBTTagList pendingList = new NBTTagList();
        for (Pending p : pending) {
            NBTTagCompound c = new NBTTagCompound();
            c.setLong("pos", p.pos);
            c.setString("id", p.artifactId);
            c.setLong("due", p.due);
            pendingList.appendTag(c);
        }
        tag.setTag("pending", pendingList);
        return tag;
    }
}
