package br.com.tr.personal_finance_api.config;

import br.com.tr.personal_finance_api.security.BoundedPasswordEncoder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityBeansConfigTest {

    private static final String ARGON2ID_PREFIX =
            "{argon2id}$argon2id$v=19$m=19456,t=2,p=1$";

    private final PasswordEncoder encoder =
            new SecurityBeansConfig().passwordEncoder(8, Duration.ofSeconds(2));

    @Test
    @DisplayName("Deve expor o encoder com limite de concorrência de hashing")
    void shouldExposeTheBoundedEncoder() {
        assertInstanceOf(BoundedPasswordEncoder.class, encoder);
    }

    @Test
    @DisplayName("Deve gerar hashes Argon2id com os parâmetros mínimos da OWASP")
    void shouldEncodeWithArgon2idUsingOwaspParameters() {
        String hash = encoder.encode("correct horse battery staple");

        assertTrue(hash.startsWith(ARGON2ID_PREFIX));
    }

    @Test
    @DisplayName("Deve gerar hashes diferentes para a mesma senha (salt aleatório)")
    void shouldUseRandomSalt() {
        String first = encoder.encode("same-password");
        String second = encoder.encode("same-password");

        assertNotEquals(first, second);
        assertTrue(encoder.matches("same-password", first));
        assertTrue(encoder.matches("same-password", second));
    }

    @Test
    @DisplayName("Deve aceitar a senha correta e rejeitar a incorreta")
    void shouldVerifyPasswords() {
        String hash = encoder.encode("correct-password");

        assertTrue(encoder.matches("correct-password", hash));
        assertFalse(encoder.matches("wrong-password", hash));
    }

    @Test
    @DisplayName("Não deve truncar senhas acima de 72 bytes")
    void shouldNotTruncatePasswordsLongerThanSeventyTwoBytes() {
        String firstSeventyTwo = "a".repeat(72);
        String hash = encoder.encode(firstSeventyTwo + "X");

        assertTrue(encoder.matches(firstSeventyTwo + "X", hash));
        assertFalse(encoder.matches(firstSeventyTwo + "Y", hash));
    }

    @Test
    @DisplayName("Deve verificar hashes BCrypt legados sem prefixo")
    void shouldVerifyLegacyBcryptHashesWithoutPrefix() {
        String legacyHash = new BCryptPasswordEncoder().encode("legacy-password");

        assertTrue(legacyHash.startsWith("$2"));
        assertTrue(encoder.matches("legacy-password", legacyHash));
        assertFalse(encoder.matches("other-password", legacyHash));
    }

    @Test
    @DisplayName("Deve verificar hashes BCrypt legados com o prefixo {bcrypt}")
    void shouldVerifyLegacyBcryptHashesWithPrefix() {
        String legacyHash = "{bcrypt}" + new BCryptPasswordEncoder().encode("legacy-password");

        assertTrue(encoder.matches("legacy-password", legacyHash));
        assertFalse(encoder.matches("other-password", legacyHash));
    }

    @Test
    @DisplayName("Deve marcar hashes BCrypt para atualização")
    void shouldFlagLegacyHashesForUpgrade() {
        String bcryptHash = new BCryptPasswordEncoder().encode("legacy-password");

        assertTrue(encoder.upgradeEncoding(bcryptHash));
        assertTrue(encoder.upgradeEncoding("{bcrypt}" + bcryptHash));
    }

    @Test
    @DisplayName("Não deve marcar hashes Argon2id atuais para atualização")
    void shouldNotFlagCurrentHashesForUpgrade() {
        assertFalse(encoder.upgradeEncoding(encoder.encode("current-password")));
    }

    @Test
    @DisplayName("O hash gerado deve caber na coluna password_hash (255 caracteres)")
    void shouldProduceHashesThatFitTheColumn() {
        String hash = encoder.encode("a".repeat(128));

        assertTrue(hash.length() <= 255);
    }
}