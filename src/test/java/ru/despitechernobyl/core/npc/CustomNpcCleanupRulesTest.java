package ru.despitechernobyl.core.npc;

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
}
