package com.safeway.tech.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Objects;

public class InMemoryRateLimitStore implements RateLimitStore {

    static final int DEFAULT_MAX_BUCKETS = 10_000;
    static final long CAPACITY = 5;
    static final long REFILL_TOKENS = 10;
    static final Duration REFILL_PERIOD = Duration.ofMinutes(1);
    private static final long IDLE_TIMEOUT_NANOS =
            REFILL_PERIOD.multipliedBy(CAPACITY).dividedBy(REFILL_TOKENS).toNanos();

    private final LinkedHashMap<String, BucketEntry> buckets = new LinkedHashMap<>(16, 0.75f, true);
    private final int maxBuckets;
    private final TimeMeter timeMeter;

    public InMemoryRateLimitStore() {
        this(DEFAULT_MAX_BUCKETS, TimeMeter.SYSTEM_NANOTIME);
    }

    InMemoryRateLimitStore(int maxBuckets, TimeMeter timeMeter) {
        if (maxBuckets <= 0) {
            throw new IllegalArgumentException("maxBuckets must be positive");
        }
        this.maxBuckets = maxBuckets;
        this.timeMeter = Objects.requireNonNull(timeMeter);
    }

    @Override
    public synchronized boolean tryConsume(String key) {
        long now = timeMeter.currentTimeNanos();
        Iterator<BucketEntry> entries = buckets.values().iterator();
        while (entries.hasNext()) {
            if (now - entries.next().lastAccessNanos() < IDLE_TIMEOUT_NANOS) {
                break;
            }
            entries.remove();
        }

        BucketEntry entry = buckets.get(key);
        if (entry == null) {
            if (buckets.size() >= maxBuckets) {
                return false;
            }
            entry = new BucketEntry(createNewBucket(), now);
        }

        boolean consumed = entry.bucket().tryConsume(1);
        // Retain the bucket for a full refill after consumption, including denied attempts.
        buckets.put(key, new BucketEntry(entry.bucket(), timeMeter.currentTimeNanos()));
        return consumed;
    }

    private Bucket createNewBucket() {
        Bandwidth bandwidth = Bandwidth.builder()
                .capacity(CAPACITY)
                .refillGreedy(REFILL_TOKENS, REFILL_PERIOD)
                .build();

        return Bucket.builder()
                .addLimit(bandwidth)
                .withCustomTimePrecision(timeMeter)
                .build();
    }

    private record BucketEntry(Bucket bucket, long lastAccessNanos) {
    }
}
