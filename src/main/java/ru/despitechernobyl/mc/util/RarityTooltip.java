package ru.despitechernobyl.mc.util;

import java.util.List;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.text.TextFormatting;
import ru.despitechernobyl.core.Rarity;

/** Строка «Редкость» в подсказке предмета: цвет и перевод относятся к Minecraft, поэтому живут здесь. */
public final class RarityTooltip {

    public static void add(List<String> tooltip, Rarity rarity) {
        tooltip.add(colorOf(rarity) + I18n.format("rarity.despitechernobyl." + rarity.getKey()));
    }

    private static TextFormatting colorOf(Rarity rarity) {
        switch (rarity) {
            case UNCOMMON:
                return TextFormatting.GREEN;
            case RARE:
                return TextFormatting.AQUA;
            case EPIC:
                return TextFormatting.LIGHT_PURPLE;
            case COMMON:
            default:
                return TextFormatting.GRAY;
        }
    }

    private RarityTooltip() {
    }
}
