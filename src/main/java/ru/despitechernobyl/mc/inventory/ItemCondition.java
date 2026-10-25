package ru.despitechernobyl.mc.inventory;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.PlacedItem;

/**
 * Состояние предмета в процентах на обычной стопке Minecraft (предмет на земле, лут из таблицы, обломки ящика): число в NBT.
 * Нет записи значит новый предмет (100%). В сетке игрока состояние хранится само ({@link PlacedItem#getCondition()}),
 * здесь только перенос между сеткой и миром.
 */
public final class ItemCondition {

    public static final String KEY = "DcCondition";

    private ItemCondition() {
    }

    /** Состояние стопки в процентах (100, если запись отсутствует). */
    public static float read(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(KEY) ? Condition.clamp(tag.getFloat(KEY)) : Condition.MAX;
    }

    /** Записывает состояние. Полное состояние (100%) не пишется: такая стопка остаётся чистой и сливается с обычными. */
    public static ItemStack write(ItemStack stack, float condition) {
        float c = Condition.clamp(condition);
        if (c >= Condition.MAX) {
            NBTTagCompound tag = stack.getTagCompound();
            if (tag != null) {
                tag.removeTag(KEY);
                if (tag.hasNoTags()) {
                    stack.setTagCompound(null);
                }
            }
            return stack;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            stack.setTagCompound(tag);
        }
        tag.setFloat(KEY, c);
        return stack;
    }

    /** Стопка Minecraft для предмета из сетки (с его состоянием), или null, если такого предмета нет в игре. */
    public static ItemStack toStack(PlacedItem placed, int count) {
        Item item = Item.REGISTRY.getObject(new ResourceLocation(placed.getSpec().getId()));
        if (item == null) {
            return null;
        }
        return write(new ItemStack(item, count), placed.getCondition());
    }
}
