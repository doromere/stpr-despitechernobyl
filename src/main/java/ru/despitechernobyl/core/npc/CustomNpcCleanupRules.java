package ru.despitechernobyl.core.npc;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Чистые правила зачистки Custom NPCs для Despite Chernobyl (без зависимостей от Minecraft/Forge).
 * Разделяет предметы Custom NPCs на вырезанные полностью и админ-инструменты только для операторов.
 */
public final class CustomNpcCleanupRules {

    public static final String MOD_ID = "customnpcs";

    /** Предметы и блоки Custom NPCs, которые вырезаются из игры (рецепты, вкладки, использование). */
    public static final Set<String> REMOVED_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "customnpcs:npcsoulstoneempty",
            "customnpcs:npcsoulstonefilled",
            "customnpcs:npcteleporter",
            "customnpcs:npcmounter",
            "customnpcs:npccarpentybench",
            "customnpcs:npcmailbox"
    )));

    /** Инструменты и служебные блоки Custom NPCs, доступные только оператору в творческом режиме. */
    public static final Set<String> ADMIN_ONLY_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "customnpcs:npcwand",
            "customnpcs:npcmobcloner",
            "customnpcs:npcmovingpath",
            "customnpcs:npcscripter",
            "customnpcs:scripted_item",
            "customnpcs:nbt_book",
            "customnpcs:npcscripteddoortool",
            "customnpcs:npcborder",
            "customnpcs:npcwaypoint",
            "customnpcs:npcscripted",
            "customnpcs:npcscripteddoor",
            "customnpcs:npcredstoneblock",
            "customnpcs:npcbuilderblock",
            "customnpcs:npccopyblock"
    )));

    private CustomNpcCleanupRules() {
    }

    public static boolean isCustomNpcsDomain(String namespace) {
        return MOD_ID.equals(namespace);
    }

    public static boolean isRemovedItem(String registryId) {
        return registryId != null && REMOVED_IDS.contains(registryId);
    }

    public static boolean isAdminOnlyItem(String registryId) {
        return registryId != null && ADMIN_ONLY_IDS.contains(registryId);
    }

    public static boolean shouldRemoveRecipe(String recipeDomain) {
        return isCustomNpcsDomain(recipeDomain);
    }

    /**
     * Проверяет, разрешено ли игроку использовать или ставить данный предмет/блок.
     * Вырезанные предметы запрещены всем; админ-инструменты разрешены только оператору в творческом режиме.
     */
    public static boolean canUse(String registryId, boolean isOperator, boolean isCreative) {
        if (registryId == null) {
            return true;
        }
        if (isRemovedItem(registryId)) {
            return false;
        }
        if (isAdminOnlyItem(registryId)) {
            return isOperator && isCreative;
        }
        return true;
    }
}
