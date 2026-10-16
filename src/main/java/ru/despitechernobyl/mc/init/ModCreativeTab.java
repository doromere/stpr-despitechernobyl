package ru.despitechernobyl.mc.init;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import ru.despitechernobyl.Reference;

/** Вкладка творческого режима. */
public final class ModCreativeTab {

    public static final CreativeTabs TAB = new CreativeTabs(Reference.MOD_ID) {
        @Override
        public ItemStack getTabIconItem() {
            return new ItemStack(ModItems.BANDAGE);
        }
    };

    private ModCreativeTab() {
    }
}
