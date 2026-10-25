package ru.despitechernobyl.mc.crafting;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import ru.despitechernobyl.core.crafting.RecipeBook;

/** Какие рецепты изучил игрок (чертежи): capability Forge, живёт с игроком, сохраняется в его данных и не пропадает после смерти. */
public class PlayerRecipes implements ICapabilitySerializable<NBTTagCompound> {

    private static final String KEY = "learned";

    @CapabilityInject(PlayerRecipes.class)
    public static Capability<PlayerRecipes> CAPABILITY = null;

    private RecipeBook book = new RecipeBook();

    public RecipeBook getBook() {
        return book;
    }

    public void setBook(RecipeBook book) {
        this.book = book;
    }

    /** Книга рецептов игрока или null (если у игрока ещё нет capability). */
    public static RecipeBook of(EntityPlayer player) {
        PlayerRecipes holder = holder(player);
        return holder == null ? null : holder.book;
    }

    public static PlayerRecipes holder(EntityPlayer player) {
        return player.getCapability(CAPABILITY, null);
    }

    public static void register() {
        CapabilityManager.INSTANCE.register(PlayerRecipes.class, new Capability.IStorage<PlayerRecipes>() {
            @Override
            public NBTBase writeNBT(Capability<PlayerRecipes> capability, PlayerRecipes instance, EnumFacing side) {
                return instance.serializeNBT();
            }

            @Override
            public void readNBT(Capability<PlayerRecipes> capability, PlayerRecipes instance, EnumFacing side, NBTBase nbt) {
                if (nbt instanceof NBTTagCompound) {
                    instance.deserializeNBT((NBTTagCompound) nbt);
                }
            }
        }, PlayerRecipes::new);
    }

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CAPABILITY;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        return capability == CAPABILITY ? (T) this : null;
    }

    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (String id : book.learnedIds()) {
            list.appendTag(new NBTTagString(id));
        }
        tag.setTag(KEY, list);
        return tag;
    }

    @Override
    public void deserializeNBT(NBTTagCompound tag) {
        Set<String> ids = new HashSet<>();
        NBTTagList list = tag.getTagList(KEY, 8);
        for (int i = 0; i < list.tagCount(); i++) {
            ids.add(list.getStringTagAt(i));
        }
        book = new RecipeBook(ids);
    }
}
