package ru.despitechernobyl.mc.inventory;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.PlacedItem;

/**
 * Состояние предмета (износ в процентах, ступень улучшения, модификации) на обычной стопке Minecraft: предмет на земле, лут из таблицы,
 * обломки ящика. Записи в NBT: {@code DcCondition} (число, нет записи значит 100%), {@code DcGrade} (ступень, нет значит 0),
 * {@code DcMods} (список имён модификаций). Таблицы лута могут задавать их через set_nbt.
 * В сетке игрока состояние хранится само ({@link PlacedItem#getState()}), здесь только перенос между сеткой и миром.
 */
public final class ItemCondition {

    public static final String KEY = "DcCondition";
    public static final String GRADE_KEY = "DcGrade";
    public static final String MODS_KEY = "DcMods";

    private ItemCondition() {
    }

    /** Состояние стопки (новое, если записей нет). */
    public static ItemState readState(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            return ItemState.NEW;
        }
        float condition = tag.hasKey(KEY) ? Condition.clamp(tag.getFloat(KEY)) : Condition.MAX;
        int grade = tag.hasKey(GRADE_KEY) ? tag.getInteger(GRADE_KEY) : 0;
        List<String> mods = new ArrayList<>();
        if (tag.hasKey(MODS_KEY, 9)) {
            NBTTagList list = tag.getTagList(MODS_KEY, 8);
            for (int i = 0; i < list.tagCount(); i++) {
                mods.add(list.getStringTagAt(i));
            }
        }
        return new ItemState(condition, grade, mods);
    }

    /** Записывает состояние. Стандартные значения (100%, без улучшений) не пишутся: такая стопка остаётся чистой и сливается с обычными. */
    public static ItemStack writeState(ItemStack stack, ItemState state) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag != null) {
            tag.removeTag(KEY);
            tag.removeTag(GRADE_KEY);
            tag.removeTag(MODS_KEY);
        }
        if (!state.isNew()) {
            if (tag == null) {
                tag = new NBTTagCompound();
                stack.setTagCompound(tag);
            }
            if (state.getCondition() < Condition.MAX) {
                tag.setFloat(KEY, state.getCondition());
            }
            if (state.getGrade() > 0) {
                tag.setInteger(GRADE_KEY, state.getGrade());
            }
            if (!state.getMods().isEmpty()) {
                NBTTagList list = new NBTTagList();
                for (String mod : state.getMods()) {
                    list.appendTag(new NBTTagString(mod));
                }
                tag.setTag(MODS_KEY, (NBTBase) list);
            }
        }
        if (tag != null && tag.hasNoTags()) {
            stack.setTagCompound(null);
        }
        return stack;
    }

    /** Стопка Minecraft для предмета из сетки (с его состоянием), или null, если такого предмета нет в игре. */
    public static ItemStack toStack(PlacedItem placed, int count) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(placed.getSpec().getId()));
        if (item == null) {
            return null;
        }
        return writeState(new ItemStack(item, count), placed.getState());
    }
}
