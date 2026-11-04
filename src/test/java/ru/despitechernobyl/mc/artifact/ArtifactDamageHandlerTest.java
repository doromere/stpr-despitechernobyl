package ru.despitechernobyl.mc.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import net.minecraft.util.DamageSource;
import org.junit.Test;

public class ArtifactDamageHandlerTest {

    @Test
    public void reductionFollowsThePercentAndIsCapped() {
        assertEquals(3.0F, ArtifactDamageHandler.reduce(3.0F, 0.0), 1e-6F);
        assertEquals(2.76F, ArtifactDamageHandler.reduce(3.0F, 8.0), 1e-5F);
        assertEquals(0.3F, ArtifactDamageHandler.reduce(3.0F, 90.0), 1e-5F);
        assertEquals("not more than 90 percent", 0.3F, ArtifactDamageHandler.reduce(3.0F, 250.0), 1e-5F);
        assertEquals(0.0F, ArtifactDamageHandler.reduce(0.0F, 50.0), 0.0F);
    }

    @Test
    public void onlyCloseMobHitsCountAsRupture() {
        // источники без мобов (падение, огонь, взрыв, магия, стрела без стрелка) разрывом не считаются
        assertFalse(ArtifactDamageHandler.isRupture(null));
        assertFalse(ArtifactDamageHandler.isRupture(DamageSource.FALL));
        assertFalse(ArtifactDamageHandler.isRupture(DamageSource.IN_FIRE));
        assertFalse(ArtifactDamageHandler.isRupture(DamageSource.MAGIC));
        assertFalse(ArtifactDamageHandler.isRupture(DamageSource.GENERIC));
    }
}
