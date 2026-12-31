package com.gimmy.player.storage;

import org.junit.Test;
import static org.junit.Assert.*;

public class StorageBoundaryTest {
    @Test public void quotaComparisonAvoidsAdditionOverflow() {
        assertTrue(StoragePolicy.fits(Long.MAX_VALUE, Long.MAX_VALUE - 10, 10));
        assertFalse(StoragePolicy.fits(Long.MAX_VALUE, Long.MAX_VALUE - 10, 11));
        assertFalse(StoragePolicy.fits(100, 10, -1));
        assertFalse(StoragePolicy.fits(100, -10, 1));
    }

    @Test public void fourMinutesAtBalancedProfileIncludesContainerAllowance() {
        assertEquals(1996800L, StoragePolicy.estimatedBytes(240000,64));
    }
}
