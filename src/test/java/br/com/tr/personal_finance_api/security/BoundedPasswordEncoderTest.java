package br.com.tr.personal_finance_api.security;

import br.com.tr.personal_finance_api.interfaces.exception.ServiceUnavailableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BoundedPasswordEncoderTest {

    @Test
    @DisplayName("Deve delegar encode, matches e upgradeEncoding")
    void shouldDelegateToTheWrappedEncoder() {
        PasswordEncoder delegate = mock(PasswordEncoder.class);
        when(delegate.encode("secret")).thenReturn("hash");
        when(delegate.matches("secret", "hash")).thenReturn(true);
        when(delegate.upgradeEncoding("hash")).thenReturn(true);

        BoundedPasswordEncoder encoder =
                new BoundedPasswordEncoder(delegate, 2, Duration.ofMillis(100));

        assertEquals("hash", encoder.encode("secret"));
        assertTrue(encoder.matches("secret", "hash"));
        assertTrue(encoder.upgradeEncoding("hash"));
    }

    @Test
    @DisplayName("Deve rejeitar limite de concorrência menor que 1")
    void shouldRejectInvalidConcurrencyLimit() {
        PasswordEncoder delegate = mock(PasswordEncoder.class);

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoundedPasswordEncoder(delegate, 0, Duration.ofSeconds(1))
        );
    }

    @Test
    @DisplayName("Deve rejeitar tempo de espera negativo")
    void shouldRejectNegativeWait() {
        PasswordEncoder delegate = mock(PasswordEncoder.class);

        assertThrows(
                IllegalArgumentException.class,
                () -> new BoundedPasswordEncoder(delegate, 1, Duration.ofSeconds(-1))
        );
    }

    @Test
    @DisplayName("Deve devolver a vaga mesmo quando o hash falha")
    void shouldReleaseThePermitWhenHashingFails() {
        PasswordEncoder delegate = mock(PasswordEncoder.class);
        when(delegate.matches("secret", "hash"))
                .thenThrow(new IllegalStateException("boom"))
                .thenReturn(true);

        BoundedPasswordEncoder encoder =
                new BoundedPasswordEncoder(delegate, 1, Duration.ofMillis(50));

        assertThrows(IllegalStateException.class, () -> encoder.matches("secret", "hash"));

        // with a single permit, this would be rejected if the first one had leaked
        assertTrue(encoder.matches("secret", "hash"));
    }

    @Test
    @DisplayName("Deve rejeitar com ServiceUnavailableException quando a capacidade esgota")
    void shouldRejectWhenCapacityIsExhausted() throws Exception {
        BlockingPasswordEncoder blocking = new BlockingPasswordEncoder();
        BoundedPasswordEncoder encoder =
                new BoundedPasswordEncoder(blocking, 1, Duration.ofMillis(50));

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try {
            Future<Boolean> running = executor.submit(() -> encoder.matches("a", "b"));
            assertTrue(blocking.entered.await(5, TimeUnit.SECONDS));

            assertThrows(
                    ServiceUnavailableException.class,
                    () -> encoder.matches("c", "d")
            );

            blocking.release.countDown();
            assertTrue(running.get(5, TimeUnit.SECONDS));

            // the capacity is available again
            assertTrue(encoder.matches("e", "f"));
        } finally {
            blocking.release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Deve rejeitar e preservar o status de interrupção quando a espera é interrompida")
    void shouldRejectAndKeepInterruptStatusWhenInterruptedWhileWaiting() throws Exception {
        BlockingPasswordEncoder blocking = new BlockingPasswordEncoder();
        BoundedPasswordEncoder encoder =
                new BoundedPasswordEncoder(blocking, 1, Duration.ofSeconds(30));

        ExecutorService executor = Executors.newSingleThreadExecutor();

        try {
            executor.submit(() -> encoder.matches("a", "b"));
            assertTrue(blocking.entered.await(5, TimeUnit.SECONDS));

            AtomicReference<Throwable> failure = new AtomicReference<>();
            AtomicBoolean interruptStatusKept = new AtomicBoolean();

            Thread waiter = new Thread(() -> {
                try {
                    encoder.matches("c", "d");
                } catch (Throwable throwable) {
                    failure.set(throwable);
                    interruptStatusKept.set(Thread.currentThread().isInterrupted());
                }
            });

            waiter.start();
            waiter.interrupt();
            waiter.join(5_000);

            assertInstanceOf(ServiceUnavailableException.class, failure.get());
            assertTrue(interruptStatusKept.get());
        } finally {
            blocking.release.countDown();
            executor.shutdownNow();
        }
    }

    /**
     * Holds the permit until released, to simulate a hash in progress.
     */
    private static final class BlockingPasswordEncoder implements PasswordEncoder {

        private final CountDownLatch entered = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);

        @Override
        public String encode(CharSequence rawPassword) {
            return "hash";
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            entered.countDown();

            try {
                release.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }

            return true;
        }
    }
}