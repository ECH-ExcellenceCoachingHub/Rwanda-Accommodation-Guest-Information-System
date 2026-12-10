package rw.ragis.guest.internal.app;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;
import rw.ragis.shared.crypto.PersonalDataProtectionProperties;

/**
 * Signed QR tokens and random secrets. A token is {@code base64url(linkId) "." base64url(HMAC)}:
 * it names a registration link and cannot be forged or altered without the signing key. It grants
 * nothing by itself; the link must also be ACTIVE. Secrets handed to a guest's device are stored
 * only as SHA-256 hashes and compared in constant time.
 */
@Component
public class RegistrationTokens {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64D = Base64.getUrlDecoder();
    private static final int MAC_BYTES = 16;
    private static final String DOMAIN = "ragis-qr-v1:";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    RegistrationTokens(SelfRegistrationProperties properties, PersonalDataProtectionProperties personalData) {
        String configured = properties.signingKey();
        if (configured == null || configured.isBlank()) {
            throw new IllegalStateException("ragis.self-registration.signing-key is not configured");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(configured.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("ragis.self-registration.signing-key is not valid base64");
        }
        if (raw.length != 32) {
            throw new IllegalStateException("ragis.self-registration.signing-key must be 32 bytes (256 bits)");
        }
        String normalized = Base64.getEncoder().encodeToString(raw);
        boolean reused = normalized.equals(personalData.blindIndexKey())
                || (personalData.encryptionKeys() != null && personalData.encryptionKeys().containsValue(normalized));
        if (reused) {
            throw new IllegalStateException("ragis.self-registration.signing-key must differ from the personal-data keys");
        }
        this.key = new SecretKeySpec(raw, "HmacSHA256");
    }

    public String tokenFor(UUID linkId) {
        byte[] id = uuidBytes(linkId);
        return B64.encodeToString(id) + "." + B64.encodeToString(mac(id));
    }

    /** The link a token names, if the token is well-formed and correctly signed. */
    public Optional<UUID> linkOf(String token) {
        if (token == null || token.length() > 80) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot != token.lastIndexOf('.')) {
            return Optional.empty();
        }
        try {
            String idPart = token.substring(0, dot);
            String sigPart = token.substring(dot + 1);
            byte[] id = B64D.decode(idPart);
            byte[] sig = B64D.decode(sigPart);
            // Canonical form only: base64 ignores unused trailing bits, so variants would decode alike.
            boolean canonical = B64.encodeToString(id).equals(idPart) && B64.encodeToString(sig).equals(sigPart);
            if (!canonical || id.length != 16 || !MessageDigest.isEqual(sig, mac(id))) {
                return Optional.empty();
            }
            ByteBuffer buffer = ByteBuffer.wrap(id);
            return Optional.of(new UUID(buffer.getLong(), buffer.getLong()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** A new random secret for the guest's device (256 bits, base64url). */
    public String newSecret() {
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        return B64.encodeToString(secret);
    }

    public static String hash(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean matches(String secret, String storedHash) {
        if (secret == null || secret.isBlank() || storedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(hash(secret).getBytes(StandardCharsets.US_ASCII),
                storedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** Human-friendly reference, e.g. {@code RG-7K3M9QX2}: Crockford base32, no 0/O/1/I/L/U. */
    public String newReference() {
        final String alphabet = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
        StringBuilder sb = new StringBuilder("RG-");
        for (int i = 0; i < 8; i++) {
            sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    private byte[] mac(byte[] id) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update(DOMAIN.getBytes(StandardCharsets.US_ASCII));
            byte[] full = mac.doFinal(id);
            byte[] truncated = new byte[MAC_BYTES];
            System.arraycopy(full, 0, truncated, 0, MAC_BYTES);
            return truncated;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Token signing failed", e);
        }
    }

    private static byte[] uuidBytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
