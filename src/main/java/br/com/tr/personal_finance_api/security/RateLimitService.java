package br.com.tr.personal_finance_api.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

@Service
public class RateLimitService {

    private static final int AUTH_REQUESTS_PER_MINUTE = 10;
    private static final int GENERAL_REQUESTS_PER_MINUTE = 100;

    /*
     * A bucket that stays idle for longer than its refill period (one minute) is
     * full again, so discarding it loses no information. Without this, the map
     * would keep one entry per client address forever.
     */
    private static final long IDLE_EVICTION_NANOS = TimeUnit.MINUTES.toNanos(5);
    private static final int CLEANUP_INTERVAL_CALLS = 1_000;

    private final Map<String, TrackedBucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger callsSinceCleanup = new AtomicInteger();
    private final LongSupplier nanoClock;

    public RateLimitService() {
        this(System::nanoTime);
    }

    // Visible for tests: lets them control the clock used to detect idle buckets.
    RateLimitService(LongSupplier nanoClock) {
        this.nanoClock = nanoClock;
    }

    public Bucket resolveBucket(String clientIp, boolean isAuthEndpoint) {
        evictIdleBucketsPeriodically();

        String bucketKey = clientIp + (isAuthEndpoint ? ":auth" : ":general");

        TrackedBucket tracked = buckets.computeIfAbsent(
                bucketKey,
                key -> new TrackedBucket(
                        createBucket(isAuthEndpoint),
                        nanoClock.getAsLong()
                )
        );

        tracked.markUsed(nanoClock.getAsLong());

        return tracked.bucket();
    }

    // Visible for tests.
    int trackedBuckets() {
        return buckets.size();
    }

    private void evictIdleBucketsPeriodically() {
        if (callsSinceCleanup.incrementAndGet() < CLEANUP_INTERVAL_CALLS) {
            return;
        }

        callsSinceCleanup.set(0);

        long now = nanoClock.getAsLong();

        buckets.values().removeIf(
                tracked -> now - tracked.lastUsedNanos() > IDLE_EVICTION_NANOS
        );
    }

    private Bucket createBucket(boolean isAuthEndpoint) {
        int capacity = isAuthEndpoint
                ? AUTH_REQUESTS_PER_MINUTE
                : GENERAL_REQUESTS_PER_MINUTE;

        return Bucket.builder()
                .addLimit(
                        Bandwidth.builder()
                                .capacity(capacity)
                                .refillIntervally(capacity, Duration.ofMinutes(1))
                                .build()
                )
                .build();
    }

    private static final class TrackedBucket {

        private final Bucket bucket;
        private volatile long lastUsedNanos;

        private TrackedBucket(Bucket bucket, long createdAtNanos) {
            this.bucket = bucket;
            this.lastUsedNanos = createdAtNanos;
        }

        private Bucket bucket() {
            return bucket;
        }

        private long lastUsedNanos() {
            return lastUsedNanos;
        }

        private void markUsed(long nowNanos) {
            this.lastUsedNanos = nowNanos;
        }
    }
}