package ru.despitechernobyl.core.npc;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Чистые правила зачистки Custom NPCs для Despite Chernobyl (без зависимостей от Minecraft/Forge).
 * Вырезает фэнтезийные модели/расы, лишние предметы, стандартные диалоги, квесты и роли Custom NPCs,
 * а также решает, какие старые GUI Custom NPCs перехватываются и заменяются нашим редактором NPC.
 */
public final class CustomNpcCleanupRules {

    public static final String MOD_ID = "customnpcs";

    /** Реестровое имя стандартной модели Стива (по умолчанию в EntityCustomNpc — null/пусто). */
    public static final String MODEL_STEVE = "";
    /** Реестровое имя человеческой модели Алекс с тонкими руками. */
    public static final String MODEL_ALEX = "customnpcs:customnpcalex";

    /** Что делать клиентскому перехватчику при попытке открыть GUI из Custom NPCs. */
    public enum GuiInterceptAction {
        /** Не экран Custom NPCs (или разрешённый технический экран) — не трогаем. */
        ALLOW,
        /** Экран настройки конкретного NPC — заменить на наш редактор NPC (GuiNpcStudio). */
        OPEN_NPC_STUDIO,
        /** Вырезанное глобальное или игровое меню (стандартные диалоги, квесты, банки, роли) — закрыть с подсказкой. */
        BLOCK_WITH_HINT
    }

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

    /**
     * Фэнтезийные и чужеродные сущности Custom NPCs (эльфы, гномы, орки, драконы, пони, наги, слизь,
     * големы, эндермены, фурри, скелеты, ванильные жители и старые монстры) — вырезаны из проекта.
     */
    public static final Set<String> FORBIDDEN_ENTITY_PATHS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "npcvillager",
            "npcpony",
            "npcdwarfmale",
            "npcdwarffemale",
            "npcfurrymale",
            "npcfurryfemale",
            "npczombiemale",
            "npczombiefemale",
            "npcskeleton",
            "npcorcfmale",
            "npcorcfemale",
            "npcelfmale",
            "npcelffemale",
            "npccrystal",
            "npcenderchibi",
            "npcnagamale",
            "npcnagafemale",
            "npcslime",
            "npcdragon",
            "npcenderman",
            "npcgolem"
    )));

    /** Разрешённые человеческие модели (в нижнем регистре; пустая строка = стандартный Стив). */
    public static final Set<String> ALLOWED_HUMAN_MODELS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "",
            "customnpcs:customnpc",
            "customnpcs:customnpcalex",
            "customnpcs:customnpc64x32",
            "customnpcs:customnpcclassic"
    )));

    /** Роли Custom NPCs: все стандартные роли (кроме 0 = NONE) отключены, роли ведутся в нашем NpcRole. */
    public static final int ROLE_NONE = 0;

    /**
     * Запрещённые стандартные работы Custom NPCs (JobType):
     * 1=BARD, 2=HEALER, 4=ITEMGIVER, 5=FOLLOWER, 7=CONVERSATION, 8=CHUNKLOADER, 10=BUILDER, 11=FARMER.
     */
    public static final Set<Integer> FORBIDDEN_JOB_TYPES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            1, 2, 4, 5, 7, 8, 10, 11
    )));

    private CustomNpcCleanupRules() {
    }

    public static boolean isCustomNpcsDomain(String namespace) {
        return MOD_ID.equals(namespace);
    }

    public static boolean isRemovedItem(String registryId) {
        return registryId != null && REMOVED_IDS.contains(registryId.toLowerCase(Locale.ROOT));
    }

    public static boolean isAdminOnlyItem(String registryId) {
        return registryId != null && ADMIN_ONLY_IDS.contains(registryId.toLowerCase(Locale.ROOT));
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

    /** Проверяет, относится ли сущность (по реестровому ID вроде {@code customnpcs:npcdragon}) к вырезанным фэнтези-расам. */
    public static boolean isForbiddenEntity(String registryId) {
        if (registryId == null || registryId.isEmpty()) {
            return false;
        }
        String lower = registryId.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':');
        if (colon < 0) {
            return FORBIDDEN_ENTITY_PATHS.contains(lower);
        }
        String domain = lower.substring(0, colon);
        String path = lower.substring(colon + 1);
        return MOD_ID.equals(domain) && FORBIDDEN_ENTITY_PATHS.contains(path);
    }

    /** Допустима ли модель внешности NPC (разрешены только человеческие модели Стив/Алекс). */
    public static boolean isAllowedHumanModel(String modelId) {
        if (modelId == null) {
            return true;
        }
        return ALLOWED_HUMAN_MODELS.contains(modelId.trim().toLowerCase(Locale.ROOT));
    }

    /** Приводит произвольную модель к разрешённой человеческой: Алекс остаётся Алексом, всё остальное — Стив. */
    public static String sanitizeHumanModel(String modelId) {
        if (modelId == null) {
            return MODEL_STEVE;
        }
        String lower = modelId.trim().toLowerCase(Locale.ROOT);
        if (MODEL_ALEX.equals(lower)) {
            return MODEL_ALEX;
        }
        return MODEL_STEVE;
    }

    /** Запрещена ли стандартная роль Custom NPCs (все роли кроме NONE = 0 заменены нашей системой NpcRole). */
    public static boolean isForbiddenRole(int roleType) {
        return roleType != ROLE_NONE;
    }

    /** Запрещена ли стандартная работа Custom NPCs (бард, фермер, строитель, загрузчик чанка и т.д.). */
    public static boolean isForbiddenJob(int jobType) {
        return FORBIDDEN_JOB_TYPES.contains(jobType);
    }

    /**
     * Определяет, как перехватывать GUI-экран Custom NPCs по полному имени класса.
     * Все стандартные экраны редактирования NPC подменяются нашим редактором, а стандартные диалоги,
     * квесты, роли, фэнтезийные модели и глобальные меню — блокируются.
     */
    public static GuiInterceptAction classifyGui(String guiClassName) {
        if (guiClassName == null || !guiClassName.startsWith("noppes.npcs.client.gui.")) {
            return GuiInterceptAction.ALLOW;
        }
        String simple = guiClassName.substring(guiClassName.lastIndexOf('.') + 1);
        // Экраны главного меню настройки NPC и выбора фэнтези-модели -> открываем наш GuiNpcStudio
        if (guiClassName.startsWith("noppes.npcs.client.gui.mainmenu.")
                && !"GuiNPCGlobalMainMenu".equals(simple)) {
            return GuiInterceptAction.OPEN_NPC_STUDIO;
        }
        if (guiClassName.startsWith("noppes.npcs.client.gui.model.")) {
            return GuiInterceptAction.OPEN_NPC_STUDIO;
        }
        // Глобальные меню, стандартные диалоги, квесты, роли, банки, транспорт, рецепты, почта -> закрыть с подсказкой
        if ("GuiNPCGlobalMainMenu".equals(simple)
                || guiClassName.startsWith("noppes.npcs.client.gui.global.")
                || guiClassName.startsWith("noppes.npcs.client.gui.roles.")
                || guiClassName.startsWith("noppes.npcs.client.gui.questtypes.")
                || guiClassName.startsWith("noppes.npcs.client.gui.player.")
                || simple.contains("Dialog")
                || simple.contains("Quest")
                || simple.contains("Trader")
                || simple.contains("Bank")
                || simple.contains("Transporter")
                || simple.contains("Mail")
                || simple.contains("Companion")
                || simple.contains("Follower")
                || simple.contains("Faction")) {
            return GuiInterceptAction.BLOCK_WITH_HINT;
        }
        return GuiInterceptAction.ALLOW;
    }
}
