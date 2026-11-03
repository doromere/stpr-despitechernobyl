package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static ru.despitechernobyl.core.artifact.ArtifactTestSupport.artifact;

import org.junit.Test;
import ru.despitechernobyl.core.Rarity;

public class ArtifactRarityTest {

    @Test
    public void oneWeakPlusIsCommon() {
        assertEquals(Rarity.COMMON, artifact("a", ArtifactStat.CAPACITY, 5).getRarity());
    }

    @Test
    public void strongerSinglePropertyRaisesRarity() {
        assertEquals(Rarity.UNCOMMON, artifact("a", ArtifactStat.CAPACITY, 9).getRarity());
        assertEquals(Rarity.RARE, artifact("a", ArtifactStat.STAMINA, 32).getRarity());
        assertEquals(Rarity.EPIC, artifact("a", ArtifactStat.PROTECTION_RADIATION, 260).getRarity());
    }

    @Test
    public void minusesMakeArtifactCheaper() {
        ArtifactSpec plain = artifact("a", ArtifactStat.STAMINA, 32);
        ArtifactSpec withMinus = artifact("b", ArtifactStat.STAMINA, 32, ArtifactStat.CAPACITY, -10);
        assertTrue(ArtifactRarity.score(withMinus.getEffects()) < ArtifactRarity.score(plain.getEffects()));
        assertEquals(Rarity.RARE, plain.getRarity());
        assertEquals(Rarity.UNCOMMON, withMinus.getRarity()); // минус удешевляет: был редкий, стал необычный
    }

    @Test
    public void bleedChanceIsHarmfulWhenPositive() {
        // «Дикобраз»: выводит радиацию, но повышает шанс кровотечения: дешёвый артефакт
        ArtifactSpec porcupine = artifact("p", ArtifactStat.RADIATION_REMOVAL, 0.15, ArtifactStat.BLEED_CHANCE, 25);
        assertEquals(Rarity.COMMON, porcupine.getRarity());
        assertTrue(ArtifactStat.BLEED_CHANCE.benefit(25) < 0.0);
        assertTrue(ArtifactStat.BLEED_CHANCE.benefit(-25) > 0.0); // снижение шанса кровотечения это плюс
    }

    @Test
    public void onlyPositivePropertiesWithAtLeastTwoAreEpic() {
        assertEquals(Rarity.EPIC, artifact("a", ArtifactStat.CAPACITY, 1, ArtifactStat.STAMINA, 1).getRarity());
        // одно положительное свойство без минусов не делает артефакт эпическим само по себе
        assertEquals(Rarity.COMMON, artifact("a", ArtifactStat.CAPACITY, 1).getRarity());
    }

    @Test
    public void manyMinusesWithOnePlusStayCheap() {
        ArtifactSpec junk = artifact("j", ArtifactStat.SPEED, 5, ArtifactStat.STAMINA, -40, ArtifactStat.CAPACITY, -20);
        assertEquals(Rarity.COMMON, junk.getRarity());
        assertTrue(ArtifactRarity.score(junk.getEffects()) < 0.0);
    }

    @Test
    public void rarityDoesNotDependOnPropertyOrder() {
        ArtifactSpec a = artifact("a", ArtifactStat.STAMINA, 20, ArtifactStat.SPEED, 5, ArtifactStat.BULLET_RESIST, -8);
        ArtifactSpec b = artifact("a", ArtifactStat.BULLET_RESIST, -8, ArtifactStat.SPEED, 5, ArtifactStat.STAMINA, 20);
        assertEquals(a.getRarity(), b.getRarity());
    }
}
