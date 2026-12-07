package ru.despitechernobyl.core.inventory;

import java.util.Locale;

/**
 * Вкладки-фильтры рюкзака по макету HUD v3 (art/ui/new_invent.png и new_loot.png):
 * ВСЕ, ОРУЖИЕ, МЕДИЦИНА, АРТЕФАКТЫ, ПРОЧЕЕ.
 * Чистое ядро (без Minecraft).
 */
public enum InventoryFilter {
    ALL("ВСЕ"),
    WEAPONS("ОРУЖИЕ"),
    MEDICINE("МЕДИЦИНА"),
    ARTIFACTS("АРТЕФАКТЫ"),
    OTHER("ПРОЧЕЕ");

    private final String labelRu;

    InventoryFilter(String labelRu) {
        this.labelRu = labelRu;
    }

    public String getLabelRu() {
        return labelRu;
    }

    /** Подходит ли предмет под выбранную вкладку фильтра. */
    public boolean matches(ItemSpec spec) {
        if (spec == null) {
            return false;
        }
        switch (this) {
            case ALL:
                return true;
            case WEAPONS:
                return isWeaponRelated(spec);
            case MEDICINE:
                return isMedicine(spec);
            case ARTIFACTS:
                return isArtifactRelated(spec);
            case OTHER:
                return !isWeaponRelated(spec) && !isMedicine(spec) && !isArtifactRelated(spec);
            default:
                return true;
        }
    }

    private static boolean isWeaponRelated(ItemSpec spec) {
        SlotKind kind = spec.getSlotKind();
        if (kind == SlotKind.PRIMARY_WEAPON || kind == SlotKind.SIDEARM
                || kind == SlotKind.KNIFE || kind == SlotKind.GRENADE) {
            return true;
        }
        String id = spec.getId().toLowerCase(Locale.ROOT);
        return id.contains("ammo") || id.contains("pistol") || id.contains("rifle")
                || id.contains("smg") || id.contains("mg") || id.contains("gun_")
                || id.contains("cleaning_") || id.contains("grenade") || id.contains("knife");
    }

    private static boolean isMedicine(ItemSpec spec) {
        if (spec.getHeal() > 0.0 || spec.getBleedCure() > 0.0
                || spec.getRadiationCure() > 0.0 || spec.getToxicCure() > 0.0
                || spec.getPsiCure() > 0.0 || spec.getThermalCure() > 0.0) {
            return true;
        }
        String id = spec.getId().toLowerCase(Locale.ROOT);
        return id.contains("medkit") || id.contains("bandage") || id.contains("anti_rad")
                || id.contains("antidote") || id.contains("psi_blocker") || id.contains("cooling_gel")
                || id.contains("stim");
    }

    private static boolean isArtifactRelated(ItemSpec spec) {
        return spec.isArtifact() || spec.getSlotKind() == SlotKind.ARTIFACT_CONTAINER;
    }
}
