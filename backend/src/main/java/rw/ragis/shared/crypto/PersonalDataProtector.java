package rw.ragis.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Field-level protection for personal data stored in the database.
 *
 * <ul>
 *   <li><b>Encryption</b>: AES-256-GCM with a random 96-bit IV. The ciphertext is bound to its
 *       context (for example {@code identity.guests.document_number:<guest id>}) as additional
 *       authenticated data, so a value copied to another row or column fails to decrypt. Stored
 *       form: {@code <key id>:<base64(iv | ciphertext | tag)>}; the key id allows rotation.</li>
 *   <li><b>Blind index</b>: HMAC-SHA-256 under a separate key, for exact-match lookups and
 *       duplicate detection without decrypting. Without the key the index cannot be reversed by
 *       enumerating candidate values (unlike a plain hash of a structured identifier).</li>
 * </ul>
 *
 * Construction fails if a key is missing, malformed, shorter than 256 bits, or reused between
 * encryption and blind indexing - a misconfigured deployment does not start.
 */
@Component
public class PersonalDataProtector {

    private static final Pattern KEY_ID = Pattern.compile("^[A-Za-z0-9_-]{1,16}$");
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, SecretKey> encryptionKeys = new HashMap<>();
    private final String activeKeyId;
    private final SecretKey blindIndexKey;

    public PersonalDataProtector(PersonalDataProtectionProperties properties) {
        if (properties.encryptionKeys() == null || properties.encryptionKeys().isEmpty()) {
            throw new IllegalStateException("ragis.security.personal-data.encryption-keys is not configured");
        }
        properties.encryptionKeys().forEach((id, value) -> {
            if (!KEY_ID.matcher(id).matches()) {
                throw new IllegalStateException("Invalid personal-data key id: " + id);
            }
            encryptionKeys.put(id, new SecretKeySpec(decodeKey("encryption-keys." + id, value), "AES"));
        });
        this.activeKeyId = properties.activeKeyId();
        if (activeKeyId == null || !encryptionKeys.containsKey(activeKeyId)) {
            throw new IllegalStateException("ragis.security.personal-data.active-key-id must name a configured key");
        }
        byte[] indexKey = decodeKey("blind-index-key", properties.blindIndexKey());
        for (SecretKey key : encryptionKeys.values()) {
            if (MessageDigest.isEqual(key.getEncoded(), indexKey)) {
                throw new IllegalStateException("The blind-index key must differ from every encryption key");
            }
        }
        this.blindIndexKey = new SecretKeySpec(indexKey, "HmacSHA256");
    }

    private static byte[] decodeKey(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("ragis.security.personal-data." + name + " is not configured");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(value.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("ragis.security.personal-data." + name + " is not valid base64");
        }
        if (key.length != 32) {
            throw new IllegalStateException("ragis.security.personal-data." + name + " must be 32 bytes (256 bits)");
        }
        return key;
    }

    /** Encrypts {@code plaintext} bound to {@code context}; null stays null. */
    public String encrypt(String plaintext, String context) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKeys.get(activeKeyId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[IV_BYTES + sealed.length];
            System.arraycopy(iv, 0, out, 0, IV_BYTES);
            System.arraycopy(sealed, 0, out, IV_BYTES, sealed.length);
            return activeKeyId + ":" + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encryption failed", e);
        }
    }

    /**
     * Decrypts a value produced by {@link #encrypt}. A tampered value, a value from another context
     * or an unknown key id is an integrity failure and raises an exception - never a wrong value.
     */
    public String decrypt(String stored, String context) {
        if (stored == null) {
            return null;
        }
        int sep = stored.indexOf(':');
        SecretKey key = sep > 0 ? encryptionKeys.get(stored.substring(0, sep)) : null;
        if (key == null) {
            throw new PersonalDataIntegrityException("Unknown or missing key id");
        }
        try {
            byte[] raw = Base64.getDecoder().decode(stored.substring(sep + 1));
            if (raw.length < IV_BYTES + TAG_BITS / 8) {
                throw new PersonalDataIntegrityException("Ciphertext too short");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(raw, IV_BYTES, raw.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new PersonalDataIntegrityException("Decryption failed (tampered value or wrong context)");
        }
    }

    /** True when the value was encrypted under a key other than the active one (re-encrypt on write). */
    public boolean needsReencryption(String stored) {
        return stored != null && !stored.startsWith(activeKeyId + ":");
    }

    /**
     * Keyed blind index of an already-normalized value, separated by {@code domain} so the same
     * value in different fields yields unrelated indexes. Returns 64 lowercase hex characters.
     */
    public String blindIndex(String domain, String normalizedValue) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(blindIndexKey);
            mac.update(domain.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return HexFormat.of().formatHex(mac.doFinal(normalizedValue.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Blind index computation failed", e);
        }
    }

    /** Raised when stored personal data fails authentication. Never carries the data itself. */
    public static final class PersonalDataIntegrityException extends RuntimeException {
        PersonalDataIntegrityException(String message) {
            super(message);
        }
    }
}
