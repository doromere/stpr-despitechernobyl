package ru.despitechernobyl.core.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CustomNpcCleanupRulesTest {

    @Test
    public void removedItemsAreAlwaysBlocked() {
        for (String id : new String[]{
                "customnpcs:npcsoulstoneempty",
                "customnpcs:npcsoulstonefilled",
                "customnpcs:npcteleporter",
                "customnpcs:npcmounter",
                "customnpcs:npccarpentybench",
                "customnpcs:npcmailbox"
        }) {
            assertTrue(CustomNpcCleanupRules.isRemovedItem(id));
            assertFalse(CustomNpcCleanupRules.canUse(id, false, false));
            assertFalse(CustomNpcCleanupRules.canUse(id, true, true));
        }
    }

    @Test
    public void adminItemsRequireOperatorAndCreative() {
        for (String id : new String[]{
                "customnpcs:npcwand",
                "customnpcs:npcmobcloner",
                "customnpcs:npcborder",
                "customnpcs:npcwaypoint"
        }) {
            assertTrue(CustomNpcCleanupRules.isAdminOnlyItem(id));
            assertFalse(CustomNpcCleanupRules.canUse(id, false, false));
            assertFalse(CustomNpcCleanupRules.canUse(id, true, false));
            assertFalse(CustomNpcCleanupRules.canUse(id, false, true));
            assertTrue(CustomNpcCleanupRules.canUse(id, true, true));
        }
    }

    @Test
    public void nonCustomNpcsItemsAndRecipesMatchExpectations() {
        assertTrue(CustomNpcCleanupRules.canUse("despitechernobyl:anti_rad", false, false));
        assertTrue(CustomNpcCleanupRules.shouldRemoveRecipe("customnpcs"));
        assertFalse(CustomNpcCleanupRules.shouldRemoveRecipe("despitechernobyl"));
    }

    @Test
    public void fantasyEntitiesAreForbiddenAndHumansAllowed() {
        for (String id : new String[]{
                "customnpcs:NpcDragon",
                "customnpcs:npcpony",
                "customnpcs:npcelfmale",
                "customnpcs:npcdwarffemale",
                "customnpcs:npcorcfmale",
                "customnpcs:npcnagamale",
                "customnpcs:NpcSlime",
                "customnpcs:npcGolem",
                "customnpcs:npccrystal",
                "customnpcs:npcfurrymale",
                "customnpcs:npcEnderman",
                "customnpcs:npcvillager"
        }) {
            assertTrue("Expected forbidden: " + id, CustomNpcCleanupRules.isForbiddenEntity(id));
        }
        assertFalse(CustomNpcCleanupRules.isForbiddenEntity("customnpcs:CustomNpc"));
        assertFalse(CustomNpcCleanupRules.isForbiddenEntity("customnpcs:CustomNpcAlex"));
        assertFalse(CustomNpcCleanupRules.isForbiddenEntity("minecraft:zombie"));
    }

    @Test
    public void modelsRolesJobsAndGuisAreFiltered() {
        assertTrue(CustomNpcCleanupRules.isAllowedHumanModel(""));
        assertTrue(CustomNpcCleanupRules.isAllowedHumanModel("customnpcs:CustomNpcAlex"));
        assertFalse(CustomNpcCleanupRules.isAllowedHumanModel("customnpcs:NpcDragon"));
        assertFalse(CustomNpcCleanupRules.isAllowedHumanModel("minecraft:pig"));

        assertEquals(CustomNpcCleanupRules.MODEL_ALEX, CustomNpcCleanupRules.sanitizeHumanModel("customnpcs:CustomNpcAlex"));
        assertEquals(CustomNpcCleanupRules.MODEL_STEVE, CustomNpcCleanupRules.sanitizeHumanModel("customnpcs:NpcDragon"));

        assertFalse(CustomNpcCleanupRules.isForbiddenRole(0));
        assertTrue(CustomNpcCleanupRules.isForbiddenRole(1)); // Trader
        assertTrue(CustomNpcCleanupRules.isForbiddenRole(3)); // Bank
        assertTrue(CustomNpcCleanupRules.isForbiddenRole(7)); // Dialog

        assertFalse(CustomNpcCleanupRules.isForbiddenJob(0));
        assertTrue(CustomNpcCleanupRules.isForbiddenJob(1)); // Bard
        assertTrue(CustomNpcCleanupRules.isForbiddenJob(8)); // ChunkLoader
        assertTrue(CustomNpcCleanupRules.isForbiddenJob(11)); // Farmer

        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.OPEN_NPC_STUDIO,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.mainmenu.GuiNpcDisplay"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.OPEN_NPC_STUDIO,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.model.GuiCreationEntities"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.BLOCK_WITH_HINT,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.mainmenu.GuiNPCGlobalMainMenu"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.BLOCK_WITH_HINT,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.global.GuiNPCManageDialogs"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.BLOCK_WITH_HINT,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.global.GuiNPCManageQuest"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.BLOCK_WITH_HINT,
                CustomNpcCleanupRules.classifyGui("noppes.npcs.client.gui.roles.GuiNpcTraderSetup"));
        assertEquals(CustomNpcCleanupRules.GuiInterceptAction.ALLOW,
                CustomNpcCleanupRules.classifyGui("ru.despitechernobyl.mc.client.npc.GuiNpcStudio"));
    }
}
