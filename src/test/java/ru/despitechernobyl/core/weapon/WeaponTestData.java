package ru.despitechernobyl.core.weapon;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Числа HK416 (кадры автора) и обвесы для проверок. */
final class WeaponTestData {

    static WeaponClips clips() {
        // бездействие 100, затвор назад 170, перезарядка 248-458, осмотр 491-720, такт выстрела 166-174, гильза 160-205
        return new WeaponClips(60, 100, 170, 248, 458, 491, 720, 166, 174, 160, 205);
    }

    static WeaponLayout layout() {
        List<String> none = Collections.<String>emptyList();
        return new WeaponLayout(Arrays.asList("base", "arms"), Arrays.asList(
                new Attachment("suppressor", "muzzle", Arrays.asList("suppressor"), none, 0, false),
                new Attachment("grenade_launcher", "underbarrel", Arrays.asList("launcher"), none, 0, false),
                new Attachment("foregrip", "underbarrel", Arrays.asList("foregrip"), none, 0, false),
                new Attachment("tactical_block", "rail", Arrays.asList("laser"), Arrays.asList("laser_beam"), 0, true),
                new Attachment("mag_45", "magazine", Arrays.asList("mag45"), none, 45, false),
                new Attachment("mag_60", "magazine", Arrays.asList("mag60"), none, 60, false)))
                .withSlotDefault("magazine", "mag30", 30);
    }

    private WeaponTestData() {
    }
}
