package ru.despitechernobyl.core.economy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MoneyBalanceTest {

    @Test
    public void startsAtZeroAndClampsNegative() {
        assertEquals(0L, new MoneyBalance().getBalance());
        assertEquals(0L, new MoneyBalance(-500L).getBalance());

        MoneyBalance b = new MoneyBalance(100L);
        b.setBalance(-10L);
        assertEquals(0L, b.getBalance());
    }

    @Test
    public void addAndSpendRespectNonNegativeAndOverflow() {
        MoneyBalance b = new MoneyBalance(1000L);
        assertFalse(b.add(0L));
        assertFalse(b.add(-50L));
        assertTrue(b.add(500L));
        assertEquals(1500L, b.getBalance());

        assertTrue(b.canAfford(1500L));
        assertFalse(b.canAfford(1501L));
        assertFalse(b.spend(0L));
        assertFalse(b.spend(2000L));
        assertEquals(1500L, b.getBalance());

        assertTrue(b.spend(400L));
        assertEquals(1100L, b.getBalance());

        b.setBalance(Long.MAX_VALUE - 10L);
        assertTrue(b.add(100L));
        assertEquals(Long.MAX_VALUE, b.getBalance());
    }

    @Test
    public void formatUsesSpacesEveryThreeDigits() {
        assertEquals("0 руб.", MoneyBalance.format(0L));
        assertEquals("500 руб.", MoneyBalance.format(500L));
        assertEquals("1 500 руб.", MoneyBalance.format(1500L));
        assertEquals("1 250 000 руб.", MoneyBalance.format(1250000L));
    }
}
