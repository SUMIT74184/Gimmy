package com.gimmy.player.storage;

import org.junit.Test;
import static org.junit.Assert.*;

public class StoragePolicyTest {
    @Test public void fourMinuteBalancedEstimateIncludesOverhead() {
        assertEquals(1_996_800, StoragePolicy.estimatedBytes(240_000, 64));
        assertTrue(StoragePolicy.fits(StoragePolicy.DEFAULT_QUOTA, 0,
                2500 * StoragePolicy.estimatedBytes(240_000, 64)));
    }

    @Test public void quotaAllowsExactFit() {
        assertTrue(StoragePolicy.fits(500, 490, 10));
        assertFalse(StoragePolicy.fits(500, 490, 11));
        assertFalse(StoragePolicy.fits(500, 501, 0));
    }

    @Test public void invalidSizesAndOverflowAreRejected() {
        assertFalse(StoragePolicy.fits(500, 0, -1));
        assertFalse(StoragePolicy.fits(Long.MAX_VALUE, Long.MAX_VALUE - 1, 2));
        assertEquals(0, StoragePolicy.estimatedBytes(-1, 64));
        assertEquals(0, StoragePolicy.estimatedBytes(240_000, 0));
    }
}
