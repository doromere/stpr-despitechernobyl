package ru.despitechernobyl.util;

import java.util.List;
import net.minecraft.client.resources.I18n;

/** Общая строка «Редкость: …» для подсказок предметов. */
public final class RarityTooltip {

    public static void add(List<String> tooltip, Rarity rarity) {
        tooltip.add(rarity.getColor() + I18n.format(rarity.getTranslationKey()));
    }

    private RarityTooltip() {
    }
}
