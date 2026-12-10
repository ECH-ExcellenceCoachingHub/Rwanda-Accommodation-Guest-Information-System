package rw.ragis.shared.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rw.ragis.shared.crypto.PersonalDataProtector.PersonalDataIntegrityException;

class PersonalDataProtectorTest {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final String k1 = key();
    private final String k2 = key();
    private final String index = key();
    private final PersonalDataProtector protector = protector(Map.of("k1", k1), "k1", index);

    @Test
    void roundTripsWithFreshIvAndNoPlaintextInOutput() {
        String a = protector.encrypt("9990000000000001", "ctx:1");
        String b = protector.encrypt("9990000000000001", "ctx:1");
        assertThat(a).isNotEqualTo(b).startsWith("k1:").doesNotContain("9990000000000001");
        assertThat(protector.decrypt(a, "ctx:1")).isEqualTo("9990000000000001");
        assertThat(protector.encrypt(null, "ctx:1")).isNull();
        assertThat(protector.decrypt(null, "ctx:1")).isNull();
    }

    @Test
    void ciphertextIsBoundToItsContext() {
        String sealed = protector.encrypt("+250788000000", "identity.guests.phone:guest-a");
        assertThatThrownBy(() -> protector.decrypt(sealed, "identity.guests.phone:guest-b"))
                .isInstanceOf(PersonalDataIntegrityException.class);
    }

    @Test
    void tamperingAndUnknownKeysAreDetected() {
        String sealed = protector.encrypt("value", "ctx");
        byte[] raw = Base64.getDecoder().decode(sealed.substring(3));
        raw[raw.length - 1] ^= 1;
        String tampered = "k1:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> protector.decrypt(tampered, "ctx")).isInstanceOf(PersonalDataIntegrityException.class);
        assertThatThrownBy(() -> protector.decrypt("k9:" + sealed.substring(3), "ctx"))
                .isInstanceOf(PersonalDataIntegrityException.class);
        assertThatThrownBy(() -> protector.decrypt("garbage", "ctx")).isInstanceOf(PersonalDataIntegrityException.class);
    }

    @Test
    void rotationKeepsOldDataReadable() {
        String old = protector.encrypt("value", "ctx");
        PersonalDataProtector rotated = protector(Map.of("k1", k1, "k2", k2), "k2", index);
        assertThat(rotated.decrypt(old, "ctx")).isEqualTo("value");
        assertThat(rotated.needsReencryption(old)).isTrue();
        assertThat(rotated.encrypt("value", "ctx")).startsWith("k2:");
        // Blind indexes do not depend on the encryption key, so lookups survive rotation.
        assertThat(rotated.blindIndex("d", "v")).isEqualTo(protector.blindIndex("d", "v"));
    }

    @Test
    void blindIndexIsKeyedDeterministicAndDomainSeparated() {
        String a = protector.blindIndex("guest-document", "NATIONAL_ID|RWA|9990000000000001");
        assertThat(a).matches("^[0-9a-f]{64}$")
                .isEqualTo(protector.blindIndex("guest-document", "NATIONAL_ID|RWA|9990000000000001"))
                .isNotEqualTo(protector.blindIndex("other-domain", "NATIONAL_ID|RWA|9990000000000001"));
        PersonalDataProtector otherKey = protector(Map.of("k1", k1), "k1", key());
        assertThat(otherKey.blindIndex("guest-document", "NATIONAL_ID|RWA|9990000000000001")).isNotEqualTo(a);
    }

    @Test
    void misconfigurationFailsAtStartup() {
        assertThatThrownBy(() -> protector(Map.of(), "k1", index)).hasMessageContaining("encryption-keys");
        assertThatThrownBy(() -> protector(Map.of("k1", ""), "k1", index)).hasMessageContaining("not configured");
        assertThatThrownBy(() -> protector(Map.of("k1", "c2hvcnQ="), "k1", index)).hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> protector(Map.of("k1", "%%%"), "k1", index)).hasMessageContaining("base64");
        assertThatThrownBy(() -> protector(Map.of("k1", k1), "k2", index)).hasMessageContaining("active-key-id");
        assertThatThrownBy(() -> protector(Map.of("k1", k1), "k1", k1)).hasMessageContaining("must differ");
        assertThatThrownBy(() -> protector(Map.of("k1", k1), "k1", null)).hasMessageContaining("blind-index-key");
    }

    private static PersonalDataProtector protector(Map<String, String> keys, String active, String index) {
        return new PersonalDataProtector(new PersonalDataProtectionProperties(keys, active, index));
    }

    private static String key() {
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
