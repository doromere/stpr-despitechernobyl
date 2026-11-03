package ru.despitechernobyl.core.artifact;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ArtifactLifetimeTest {

    @Test
    public void vanishesAnHourBeforeTheNextWarning() {
        // до предупреждения 3 часа, исчезнуть за час: живут 2 часа = 144000 тиков
        long expire = ArtifactLifetime.expireTick(1000L, 3 * 3600.0, 3600.0);
        assertEquals(1000L + 2 * 3600 * 20, expire);
    }

    @Test
    public void ifLessThanAnHourIsLeftTheyLiveAlmostNoTime() {
        long expire = ArtifactLifetime.expireTick(1000L, 1800.0, 3600.0);
        assertEquals(1001L, expire);
        assertTrue(ArtifactLifetime.expired(expire, 1001L));
    }

    @Test
    public void negativeVanishTimeIsTreatedAsZero() {
        assertEquals(1000L + 600 * 20, ArtifactLifetime.expireTick(1000L, 600.0, -5.0));
    }

    @Test
    public void expiryChecks() {
        assertFalse(ArtifactLifetime.expired(0L, 999999L)); // нет срока
        assertFalse(ArtifactLifetime.expired(5000L, 4999L));
        assertTrue(ArtifactLifetime.expired(5000L, 5000L));
        assertTrue(ArtifactLifetime.expired(5000L, 9000L));
    }
}
