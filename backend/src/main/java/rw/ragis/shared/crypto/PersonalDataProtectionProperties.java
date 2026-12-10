package rw.ragis.shared.crypto;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Keys for field-level protection of personal data. Values are base64-encoded 32-byte keys supplied
 * by the environment (in deployment: the secrets manager / KMS). There are no defaults.
 *
 * @param encryptionKeys key ring by key id; old keys stay listed so existing data can be read
 *                       during rotation
 * @param activeKeyId    key used for new encryptions
 * @param blindIndexKey  separate key for blind indexes (never used for encryption)
 */
@ConfigurationProperties("ragis.security.personal-data")
public record PersonalDataProtectionProperties(Map<String, String> encryptionKeys, String activeKeyId,
                                               String blindIndexKey) {
}
