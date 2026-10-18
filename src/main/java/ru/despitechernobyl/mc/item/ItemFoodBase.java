package ru.despitechernobyl.mc.item;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.mc.util.RarityTooltip;

/** Съедобный предмет с редкостью (тушёнка и т.п.). */
public class ItemFoodBase extends ItemFood {

    private final Rarity rarity;

    public ItemFoodBase(String name, Rarity rarity, int hunger, float saturation) {
        super(hunger, saturation, false);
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

    /** Своё название из items.json (nameRu/nameEn), если оно там есть; иначе обычное из lang. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String custom = ItemNames.lookup(getRegistryName().toString(), DespiteChernobyl.proxy.language());
        return custom != null ? custom : super.getItemStackDisplayName(stack);
    }
}
