package ru.despitechernobyl.core.bleeding;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import ru.despitechernobyl.core.inventory.Condition;
import ru.despitechernobyl.core.inventory.ItemSpec;
import ru.despitechernobyl.core.inventory.ItemState;
import ru.despitechernobyl.core.inventory.ItemUse;
import ru.despitechernobyl.core.inventory.PlayerInventory;
import ru.despitechernobyl.core.inventory.PlayerNeeds;
import ru.despitechernobyl.core.inventory.QuickUse;
import ru.despitechernobyl.core.inventory.SlotKind;
import ru.despitechernobyl.core.inventory.UseProfile;
import ru.despitechernobyl.core.upgrade.ArmorStats;

import static org.junit.Assert.*;

public class BleedingTest {

    @Test
    public void levelsDecayAndDamageScaleCorrectly() {
        BleedingSettings s = BleedingSettings.DEFAULT;
        BleedingState state = new BleedingState();
        assertFalse(state.isBleeding());
        assertEquals(BleedingLevel.NONE, state.getKind(s));

        state.setLevel(25.0);
        assertEquals(BleedingLevel.LIGHT, state.getKind(s));
        double lightDmg = state.damagePerSecond(s);

        state.setLevel(55.0);
        assertEquals(BleedingLevel.MEDIUM, state.getKind(s));
        double medDmg = state.damagePerSecond(s);

        state.setLevel(85.0);
        assertEquals(BleedingLevel.HEAVY, state.getKind(s));
        double heavyDmg = state.damagePerSecond(s);

        assertTrue(lightDmg > 0.0 && medDmg > lightDmg && heavyDmg > medDmg);

        // Слабое затягивается намного быстрее сильного
        BleedingState light = new BleedingState(25.0);
        BleedingState heavy = new BleedingState(85.0);
        double lightDrop = light.tick(10.0, s);
        double heavyDrop = heavy.tick(10.0, s);
        assertTrue(lightDrop > heavyDrop * 5.0);
    }

    @Test
    public void armorBleedProtectionAndArtifactsAffectHitChanceAndAmount() {
        BleedingSettings s = BleedingSettings.DEFAULT;
        double bareChance = s.computeHitChance(6.0, 0.0, 0.0);
        double armoredChance = s.computeHitChance(6.0, 50.0, 0.0);
        double artifactChance = s.computeHitChance(6.0, 0.0, 25.0);
        assertTrue(armoredChance < bareChance);
        assertTrue(artifactChance > bareChance);
        assertEquals(bareChance * 0.5, armoredChance, 0.001);

        double bareAmount = s.computeHitAmount(6.0, 0.0);
        double armoredAmount = s.computeHitAmount(6.0, 50.0);
        assertTrue(armoredAmount < bareAmount);

        // Износ брони пропорционально снижает защиту от кровотечения
        ItemSpec suit = new ItemSpec("test:suit", 3, 3, 1, 4.0, false, SlotKind.ARMOR)
                .withBleedProtection(40.0)
                .withRepairClass("armor_light");
        assertEquals(40.0, ArmorStats.bleedProtection(suit, ItemState.NEW), 0.001);
        assertEquals(20.0, ArmorStats.bleedProtection(suit, ItemState.NEW.withCondition(50.0F)), 0.001);
        assertEquals(0.0, ArmorStats.bleedProtection(suit, ItemState.NEW.withCondition(0.0F)), 0.001);

        PlayerInventory inv = new PlayerInventory();
        inv.getLoadout().equip(suit, SlotKind.ARMOR, 0);
        assertEquals(40.0, inv.bleedProtection(), 0.001);
    }

    @Test
    public void bandageAndMedkitCureAndQuickUseKeyCRule() {
        ItemSpec bandage = ItemSpec.simple("despitechernobyl:bandage")
                .withUse(new UseProfile(0.0, 4.0, 0.0, 0.0, 2.5, 0.0, 0.0, 0.0, 70.0));
        ItemSpec medkit = ItemSpec.simple("despitechernobyl:medkit")
                .withUse(new UseProfile(0.0, 10.0, 0.0, 0.0, 2.0, 0.0, 0.0, 0.0, 25.0));

        // Можно начать применять бинт даже при полном здоровье, если идёт кровотечение
        PlayerNeeds fullHpBleeding = new PlayerNeeds(0, 0, 0, 0, 50.0, 20.0, 20.0, 20.0);
        assertTrue(ItemUse.canStart(bandage, fullHpBleeding));
        PlayerNeeds fullHpHealthy = new PlayerNeeds(0, 0, 0, 0, 0.0, 20.0, 20.0, 20.0);
        assertFalse(ItemUse.canStart(bandage, fullHpHealthy));

        // Бинт лечит кровь сильнее, аптечка слабее
        BleedingState st = new BleedingState(80.0);
        assertEquals(25.0, ItemUse.applyBleedingEffect(medkit, st), 0.001);
        assertEquals(55.0, st.getLevel(), 0.001);
        assertEquals(55.0, ItemUse.applyBleedingEffect(bandage, st), 0.001);
        assertFalse(st.isBleeding());

        // Правило клавиши C: пока есть аптечка, бинт не выбирается (даже при малой потере HP!)
        ItemSpec pickedBoth = QuickUse.chooseQuickHeal(Arrays.asList(bandage, medkit), 3.0, true);
        assertEquals(medkit.getId(), pickedBoth.getId());

        // Если аптечка кончилась — клавиша C применяет бинт
        ItemSpec pickedOnlyBandage = QuickUse.chooseQuickHeal(Collections.singletonList(bandage), 3.0, true);
        assertEquals(bandage.getId(), pickedOnlyBandage.getId());

        ItemSpec pickedOnlyBandageFullHp = QuickUse.chooseQuickHeal(Collections.singletonList(bandage), 0.0, true);
        assertEquals(bandage.getId(), pickedOnlyBandageFullHp.getId());

        // При полном HP и наличии аптечки — бинт по C не применяется
        assertNull(QuickUse.chooseQuickHeal(Arrays.asList(bandage, medkit), 0.0, true));
    }

    @Test
    public void vignetteIntensityAndPulseGrowWithLevel() {
        assertEquals(0.0F, BleedingState.vignetteIntensity(0.0), 0.0001F);
        float low = BleedingState.vignetteIntensity(20.0);
        float mid = BleedingState.vignetteIntensity(55.0);
        float high = BleedingState.vignetteIntensity(95.0);
        assertTrue(low > 0.0F && mid > low && high > mid && high <= 0.85F);
        assertTrue(BleedingState.pulseFrequencyHz(90.0) > BleedingState.pulseFrequencyHz(15.0));
    }
}
