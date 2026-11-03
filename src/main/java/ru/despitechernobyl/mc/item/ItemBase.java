package ru.despitechernobyl.mc.item;

import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import ru.despitechernobyl.DespiteChernobyl;
import ru.despitechernobyl.Reference;
import ru.despitechernobyl.mc.inventory.ItemNames;
import ru.despitechernobyl.mc.init.ModCreativeTab;
import ru.despitechernobyl.core.Rarity;
import ru.despitechernobyl.core.artifact.ArtifactCatalog;
import ru.despitechernobyl.core.artifact.ArtifactSpec;
import ru.despitechernobyl.core.artifact.ArtifactText;
import ru.despitechernobyl.mc.util.RarityTooltip;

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
        addArtifactInfo(getRegistryName().toString(), tooltip);
    }

    /** Артефакт: его свойства в подсказке (плюсы зелёным, минусы красным). Данные из artifacts.json. */
    static void addArtifactInfo(String itemId, List<String> tooltip) {
        ArtifactSpec artifact = ArtifactCatalog.current().get(itemId);
        if (artifact == null) {
            return;
        }
        String language = DespiteChernobyl.proxy.language();
        boolean ru = language != null && language.toLowerCase(Locale.ROOT).startsWith("ru");
        for (ArtifactText.Line line : ArtifactText.lines(artifact, ru)) {
            tooltip.add((line.isGood() ? TextFormatting.GREEN : TextFormatting.RED) + line.getText());
        }
    }

    /** Своё название из items.json (nameRu/nameEn), если оно там есть; иначе обычное из lang. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String custom = ItemNames.lookup(getRegistryName().toString(), DespiteChernobyl.proxy.language());
        return custom != null ? custom : super.getItemStackDisplayName(stack);
    }
}
