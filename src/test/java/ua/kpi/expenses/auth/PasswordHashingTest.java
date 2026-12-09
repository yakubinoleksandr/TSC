package ua.kpi.expenses.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.kpi.expenses.security.SecurityConfig;

/**
 * Unit tests of the password hashing configuration (Argon2id).
 */
class PasswordHashingTest {

    private final PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

    @Test
    void hashIsArgon2idAndNeverThePlainPassword() {
        String hash = encoder.encode("S3cret-password");

        assertThat(hash).startsWith("$argon2id$");
        assertThat(hash).doesNotContain("S3cret-password");
    }

    @Test
    void correctPasswordMatchesAndWrongOneDoesNot() {
        String hash = encoder.encode("S3cret-password");

        assertThat(encoder.matches("S3cret-password", hash)).isTrue();
        assertThat(encoder.matches("wrong-password", hash)).isFalse();
    }

    @Test
    void sameInputGivesDifferentHashesBecauseOfRandomSalt() {
        assertThat(encoder.encode("S3cret-password")).isNotEqualTo(encoder.encode("S3cret-password"));
    }

    @Test
    void placeholderHashOfLegacyUsersNeverMatches() {
        assertThat(encoder.matches("anything", "!")).isFalse();
    }
}
