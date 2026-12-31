package com.gimmy.player.storage;

public final class StoragePolicy {
    public static final long GB = 1_000_000_000L;
    public static final long DEFAULT_QUOTA = 5 * GB;

    private StoragePolicy() {}

    public static long estimatedBytes(long durationMs, int kbps) {
        if (durationMs <= 0 || kbps <= 0) return 0;
        double bytes = durationMs * (double) kbps / 8;
        return (long) Math.ceil(bytes * 1.04);
    }

    public static boolean fits(long limit, long used, long additional) {
        return used >= 0 && additional >= 0 && used <= limit && additional <= limit - used;
    }
}
