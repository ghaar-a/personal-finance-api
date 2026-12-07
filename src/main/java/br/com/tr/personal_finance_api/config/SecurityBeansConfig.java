package br.com.tr.personal_finance_api.config;

import br.com.tr.personal_finance_api.security.BoundedPasswordEncoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class SecurityBeansConfig {

    private static final String ARGON2ID_ID = "argon2id";
    private static final String BCRYPT_ID = "bcrypt";

    /*
     * Argon2id cost parameters: the minimum configuration recommended by the OWASP
     * Password Storage Cheat Sheet (19 MiB of memory, 2 iterations, parallelism 1).
     * Raise them as the hardware allows; every hash stores the parameters it was
     * created with, so older hashes keep verifying and are upgraded on the next login.
     */
    private static final int SALT_LENGTH_BYTES = 16;
    private static final int HASH_LENGTH_BYTES = 32;
    private static final int PARALLELISM = 1;
    private static final int MEMORY_KIB = 19_456;
    private static final int ITERATIONS = 2;

    /**
     * @param maxConcurrent how many hashes may be computed at the same time; with the
     *                      memory cost above, 8 hashes use about 150 MiB of heap
     * @param maxWait       how long a request waits for a free slot before being
     *                      rejected with 503
     */
    @Bean
    public PasswordEncoder passwordEncoder(
            @Value("${app.password-hashing.max-concurrent:8}") int maxConcurrent,
            @Value("${app.password-hashing.max-wait:2s}") Duration maxWait
    ) {
        return new BoundedPasswordEncoder(
                createDelegatingEncoder(),
                maxConcurrent,
                maxWait
        );
    }

    private PasswordEncoder createDelegatingEncoder() {
        Map<String, PasswordEncoder> encoders = new HashMap<>();

        encoders.put(
                ARGON2ID_ID,
                new Argon2PasswordEncoder(
                        SALT_LENGTH_BYTES,
                        HASH_LENGTH_BYTES,
                        PARALLELISM,
                        MEMORY_KIB,
                        ITERATIONS
                )
        );

        // Legacy: only used to verify hashes created before the Argon2id migration.
        encoders.put(BCRYPT_ID, new BCryptPasswordEncoder());

        DelegatingPasswordEncoder encoder =
                new DelegatingPasswordEncoder(ARGON2ID_ID, encoders);

        // Hashes created by the plain BCryptPasswordEncoder carry no {id} prefix.
        encoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());

        return encoder;
    }
}