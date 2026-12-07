package ru.despitechernobyl.core.npc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.radiation.HazardType;

public class NpcArmorAndStudioTest {

    private static ItemSpec heavySuit() {
        return new ItemSpec("despitechernobyl:suit_hazmat", 3, 4, 1, 8.0, true, SlotKind.ARMOR)
                .withRepairClass("armor_heavy")
                .withBulletResist(12.0)
                .withProtection(HazardType.RADIATION, 300.0)
                .withProtection(HazardType.CHEMICAL, 200.0)
                .withProtection(HazardType.THERMAL, 100.0)
                .withProtection(HazardType.ELECTRIC, 150.0);
    }

    @Test
    public void npcArmorNeverWearsAndNeverDrops() {
        NpcArmorProfile profile = new NpcArmorProfile.Builder()
                .maxHealth(80)
                .armorItemId("despitechernobyl:suit_hazmat")
                .armorGrade(5)
                .build();
        assertFalse(profile.armorWearsOnHit());
        assertFalse(profile.dropsArmorOnDeath());
    }

    @Test
    public void defenseSummaryAndDamageReductionUseArmorStats() {
        ItemSpec suit = heavySuit();
        NpcArmorProfile profile = new NpcArmorProfile.Builder()
                .maxHealth(100)
                .armorItemId(suit.getId())
                .armorGrade(0)
                .extraRuptureResist(15.0)
                .build();

        NpcArmorProfile.DefenseSummary def = profile.computeDefense(suit);
        assertEquals(12.0, def.getBulletResist(), 0.01);
        assertEquals(50.0, def.getRuptureResist(), 0.01); // 35 heavy base + 15 extra
        assertEquals(300.0, def.getProtection(HazardType.RADIATION), 0.01);
        assertEquals(150.0, def.getProtection(HazardType.ELECTRIC), 0.01);

        // Пуля 20 урона -> -12% = 17.6
        assertEquals(17.6F, profile.reduceDamage(20.0F, NpcArmorProfile.DamageKind.BULLET, suit), 0.01F);
        // Ближний бой 20 урона -> -50% = 10.0
        assertEquals(10.0F, profile.reduceDamage(20.0F, NpcArmorProfile.DamageKind.MELEE_RUPTURE, suit), 0.01F);
        // Электричество 150 рейтинга -> 150/400*90 = 33.75% снижения
        assertTrue(profile.reduceDamage(20.0F, NpcArmorProfile.DamageKind.ELECTRIC, suit) < 14.0F);
    }

    @Test
    public void invulnerableNpcTakesZeroDamage() {
        NpcArmorProfile profile = new NpcArmorProfile.Builder()
                .invulnerable(true)
                .armorItemId("despitechernobyl:suit_hazmat")
                .build();
        assertEquals(0.0F, profile.reduceDamage(50.0F, NpcArmorProfile.DamageKind.BULLET, heavySuit()), 0.001F);
        assertEquals(0.0F, profile.reduceDamage(50.0F, NpcArmorProfile.DamageKind.GENERIC, (ItemSpec) null), 0.001F);
    }

    @Test
    public void studioDataClampsAndNormalizesFields() {
        NpcStudioData data = new NpcStudioData.Builder()
                .name("   ")
                .modelKind(NpcStudioData.MODEL_ALEX)
                .scale(99)
                .pose(999)
                .orientation(-45)
                .factionId(5)
                .armor(new NpcArmorProfile.Builder().maxHealth(-5).armorGrade(99).extraRuptureResist(150.0).build())
                .build();

        assertEquals("Сталкер", data.getName());
        assertEquals(CustomNpcCleanupRules.MODEL_ALEX, data.getModelRegistryName());
        assertEquals(NpcStudioData.MAX_SCALE, data.getScale());
        assertEquals(NpcStudioData.POSE_NORMAL, data.getPose());
        assertEquals(315, data.getOrientation());
        assertEquals(2, data.getFactionId());
        assertEquals(NpcArmorProfile.MIN_HEALTH, data.getArmor().getMaxHealth());
        assertEquals(NpcArmorProfile.MAX_GRADE, data.getArmor().getArmorGrade());
        assertEquals(NpcArmorProfile.MAX_RESIST_PERCENT, data.getArmor().getExtraRuptureResist(), 0.01);
        assertEquals("Указывает", NpcStudioData.poseLabelRu(NpcStudioData.POSE_POINT));
    }

    @Test
    public void deathBodyStaysByDefaultAndRespawnModesWork() {
        NpcArmorProfile def = NpcArmorProfile.DEFAULT;
        assertEquals(NpcArmorProfile.BODY_STAY, def.getDeathBodyMode());
        assertFalse(def.hideBodyOnDeath());
        assertEquals("Остаётся лежать", NpcArmorProfile.deathBodyLabelRu(def.getDeathBodyMode()));
        assertEquals("После выброса", NpcArmorProfile.respawnModeLabelRu(NpcArmorProfile.RESPAWN_AFTER_EMISSION));
        assertEquals("Не возрождается", NpcArmorProfile.respawnModeLabelRu(NpcArmorProfile.RESPAWN_NEVER));
    }

    @Test
    public void visibilityRuleFiltersByQuestFlagsAndTimeOfDay() {
        NpcVisibilityRule nightSecret = new NpcVisibilityRule("met_guide", "betrayed_guide", NpcVisibilityRule.TIME_NIGHT);
        assertFalse(nightSecret.isVisibleFor(Collections.<String>emptySet(), 18000L));
        assertFalse(nightSecret.isVisibleFor(Collections.singleton("met_guide"), 6000L)); // день
        assertTrue(nightSecret.isVisibleFor(Collections.singleton("met_guide"), 18000L)); // ночь + нужный флаг
        java.util.Set<String> both = new java.util.HashSet<>();
        both.add("met_guide");
        both.add("betrayed_guide");
        assertFalse(nightSecret.isVisibleFor(both, 18000L)); // запрещённый флаг скрывает NPC
    }

    @Test
    public void visualGearAndPresetSanitizeCleanly() {
        NpcVisualGear gear = new NpcVisualGear.Builder()
                .headScale(5.0F)
                .bodyScale(0.1F)
                .armorModelId("despitechernobyl:suit_stalker_3d")
                .rightHandModelId("despitechernobyl:pm_pistol")
                .build();
        assertEquals(NpcVisualGear.MAX_PART_SCALE, gear.getHeadScale(), 0.001F);
        assertEquals(NpcVisualGear.MIN_PART_SCALE, gear.getBodyScale(), 0.001F);
        assertEquals("despitechernobyl:suit_stalker_3d", gear.getArmorModelId());
        assertEquals("despitechernobyl:pm_pistol", gear.getRightHandModelId());

        NpcPreset preset = new NpcPreset("  Base Guard #1! ", "Охранник базы", new NpcStudioData.Builder().build());
        assertEquals("base_guard_1", preset.getId());
        assertEquals("Охранник базы", preset.getLabel());
    }
}
