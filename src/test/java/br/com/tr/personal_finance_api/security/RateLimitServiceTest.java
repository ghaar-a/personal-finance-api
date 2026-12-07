package br.com.tr.personal_finance_api.security;

import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimitServiceTest {

    private static final int CLEANUP_INTERVAL_CALLS = 1_000;

    private final AtomicLong nanos = new AtomicLong();
    private final RateLimitService service = new RateLimitService(nanos::get);

    @Test
    @DisplayName("Deve reutilizar o bucket do mesmo cliente e tipo de endpoint")
    void shouldReuseTheBucketOfTheSameClientAndEndpointType() {
        Bucket first = service.resolveBucket("198.51.100.1", true);
        Bucket second = service.resolveBucket("198.51.100.1", true);

        assertSame(first, second);
    }

    @Test
    @DisplayName("Deve separar buckets por cliente e por tipo de endpoint")
    void shouldKeepSeparateBucketsPerClientAndEndpointType() {
        Bucket auth = service.resolveBucket("198.51.100.1", true);

        assertNotSame(auth, service.resolveBucket("198.51.100.1", false));
        assertNotSame(auth, service.resolveBucket("198.51.100.2", true));
    }

    @Test
    @DisplayName("Endpoints de autenticação devem permitir 10 requisições por minuto")
    void shouldAllowTenAuthenticationRequestsPerMinute() {
        Bucket bucket = service.resolveBucket("198.51.100.3", true);

        for (int request = 0; request < 10; request++) {
            assertTrue(bucket.tryConsume(1));
        }

        assertFalse(bucket.tryConsume(1));
    }

    @Test
    @DisplayName("Demais endpoints devem permitir 100 requisições por minuto")
    void shouldAllowOneHundredGeneralRequestsPerMinute() {
        Bucket bucket = service.resolveBucket("198.51.100.4", false);

        for (int request = 0; request < 100; request++) {
            assertTrue(bucket.tryConsume(1));
        }

        assertFalse(bucket.tryConsume(1));
    }

    @Test
    @DisplayName("Deve descartar buckets de clientes que ficaram ociosos")
    void shouldEvictBucketsThatStayedIdle() {
        for (int client = 1; client <= 5; client++) {
            service.resolveBucket("198.51.100." + client, false);
        }

        assertEquals(5, service.trackedBuckets());

        nanos.set(TimeUnit.MINUTES.toNanos(6));

        // One client stays active until the periodic cleanup runs.
        for (int call = 5; call < CLEANUP_INTERVAL_CALLS; call++) {
            service.resolveBucket("198.51.100.1", false);
        }

        assertEquals(1, service.trackedBuckets());
    }

    @Test
    @DisplayName("Não deve descartar buckets usados recentemente")
    void shouldKeepBucketsThatWereUsedRecently() {
        for (int client = 1; client <= 5; client++) {
            service.resolveBucket("198.51.100." + client, false);
        }

        nanos.set(TimeUnit.MINUTES.toNanos(1));

        for (int call = 5; call < CLEANUP_INTERVAL_CALLS; call++) {
            service.resolveBucket("198.51.100.1", false);
        }

        assertEquals(5, service.trackedBuckets());
    }
}