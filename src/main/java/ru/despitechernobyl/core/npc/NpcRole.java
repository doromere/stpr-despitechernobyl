package ru.despitechernobyl.core.npc;

/**
 * Категория профиля NPC: обычный торговец (только продаёт товары игроку),
 * скупщик (только покупает предметы у игрока) или техник (чинит за деньги и продаёт вещи для ремонта/крафта).
 */
public enum NpcRole {
    TRADER("trader", "Торговец"),
    BUYER("buyer", "Скупщик"),
    TECHNICIAN("technician", "Техник"),
    SCIENTIST("scientist", "Учёный"),
    QUEST_GIVER("quest_giver", "Сталкер");

    private final String id;
    private final String defaultLabel;

    NpcRole(String id, String defaultLabel) {
        this.id = id;
        this.defaultLabel = defaultLabel;
    }

    public String getId() {
        return id;
    }

    public String getDefaultLabel() {
        return defaultLabel;
    }

    public NpcRole next() {
        NpcRole[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public static NpcRole fromId(String id) {
        if (id != null) {
            String norm = id.trim();
            for (NpcRole role : values()) {
                if (role.id.equalsIgnoreCase(norm)) {
                    return role;
                }
            }
        }
        return TRADER;
    }
}
