package ru.despitechernobyl.item;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.init.ModCreativeTab;
import ru.despitechernobyl.util.Rarity;
import ru.despitechernobyl.util.RarityTooltip;

/** Обычный предмет мода с редкостью. Пока это предметы-заглушки для лута. */
public class ItemBase extends Item {

    private final Rarity rarity;

    public ItemBase(String name, Rarity rarity) {
        this.rarity = rarity;
        setRegistryName(Reference.MOD_ID, name);
        setUnlocalizedName(Reference.MOD_ID + "." + name);
        setCreativeTab(ModCreativeTab.TAB);
    }

    public Rarity getModRarity() {
        return rarity;
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        RarityTooltip.add(tooltip, rarity);
    }
}
