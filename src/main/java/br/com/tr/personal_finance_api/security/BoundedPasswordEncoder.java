package br.com.tr.personal_finance_api.security;

import br.com.tr.personal_finance_api.interfaces.exception.ServiceUnavailableException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Limits how many password hashes are computed at the same time.
 *
 * <p>Argon2id is deliberately memory hungry (about 19 MiB per hash with the
 * configured parameters). Without a bound, a burst of logins would multiply that
 * cost by the number of request threads. When the limit is reached, callers wait
 * for a short time and are then rejected with {@link ServiceUnavailableException}
 * instead of exhausting the heap.
 */
public class BoundedPasswordEncoder implements PasswordEncoder {

    private final PasswordEncoder delegate;
    private final Semaphore permits;
    private final Duration maxWait;

    public BoundedPasswordEncoder(PasswordEncoder delegate, int maxConcurrent, Duration maxWait) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");

        if (maxConcurrent < 1) {
            throw new IllegalArgumentException("maxConcurrent must be at least 1");
        }

        if (maxWait == null || maxWait.isNegative()) {
            throw new IllegalArgumentException("maxWait must not be negative");
        }

        this.permits = new Semaphore(maxConcurrent, true);
        this.maxWait = maxWait;
    }

    @Override
    public String encode(CharSequence rawPassword) {
        return withPermit(() -> delegate.encode(rawPassword));
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        return withPermit(() -> delegate.matches(rawPassword, encodedPassword));
    }

    @Override
    public boolean upgradeEncoding(String encodedPassword) {
        // Only inspects the stored hash; it does not compute one, so it is not limited.
        return delegate.upgradeEncoding(encodedPassword);
    }

    private <T> T withPermit(Supplier<T> hashing) {
        acquirePermit();

        try {
            return hashing.get();
        } finally {
            permits.release();
        }
    }

    private void acquirePermit() {
        boolean acquired;

        try {
            acquired = permits.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw busy();
        }

        if (!acquired) {
            throw busy();
        }
    }

    private ServiceUnavailableException busy() {
        return new ServiceUnavailableException(
                "Service temporarily unavailable. Try again later."
        );
    }
}