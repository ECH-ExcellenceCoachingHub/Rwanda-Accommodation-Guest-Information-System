package rw.ragis.guest.internal.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import rw.ragis.shared.crypto.PersonalDataProtectionProperties;

class RegistrationTokensTest {

    private static String key() {
        byte[] k = new byte[32];
        new SecureRandom().nextBytes(k);
        return Base64.getEncoder().encodeToString(k);
    }

    private static final PersonalDataProtectionProperties PII = new PersonalDataProtectionProperties(
            Map.of("k1", key()), "k1", key());

    private static RegistrationTokens tokens(String signingKey) {
        return new RegistrationTokens(new SelfRegistrationProperties(signingKey, null, null, null), PII);
    }

    @Test
    void tokensRoundTripAndRejectTamperingOrAnotherKey() {
        RegistrationTokens a = tokens(key());
        UUID link = UUID.randomUUID();
        String token = a.tokenFor(link);
        assertThat(a.linkOf(token)).contains(link);
        assertThat(token).doesNotContain("+").doesNotContain("/").doesNotContain("=");

        char last = token.charAt(token.length() - 1);
        assertThat(a.linkOf(token.substring(0, token.length() - 1) + (last == 'A' ? 'B' : 'A'))).isEmpty();
        String otherLink = a.tokenFor(UUID.randomUUID());
        assertThat(a.linkOf(token.substring(0, token.indexOf('.')) + otherLink.substring(otherLink.indexOf('.')))).isEmpty();
        assertThat(tokens(key()).linkOf(token)).isEmpty();
        assertThat(a.linkOf(null)).isEmpty();
        assertThat(a.linkOf("a.b.c")).isEmpty();
        assertThat(a.linkOf("%%%.###")).isEmpty();
    }

    @Test
    void secretsAreHashedAndComparedSafely() {
        RegistrationTokens t = tokens(key());
        String secret = t.newSecret();
        String hash = RegistrationTokens.hash(secret);
        assertThat(hash).hasSize(64).doesNotContain(secret);
        assertThat(RegistrationTokens.matches(secret, hash)).isTrue();
        assertThat(RegistrationTokens.matches(secret + "x", hash)).isFalse();
        assertThat(RegistrationTokens.matches(null, hash)).isFalse();
        assertThat(t.newReference()).matches("RG-[2-9A-HJKMNP-TV-Z]{8}");
    }

    @Test
    void theSigningKeyIsRequiredValidAndSeparateFromPersonalDataKeys() {
        assertThatThrownBy(() -> tokens(null)).hasMessageContaining("not configured");
        assertThatThrownBy(() -> tokens("short")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> tokens(Base64.getEncoder().encodeToString(new byte[16])))
                .hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> tokens(PII.blindIndexKey())).hasMessageContaining("must differ");
    }
}
