package rw.ragis.guest.internal.app;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;
import rw.ragis.integration.IdentityDocumentType;

/**
 * Normalization and format rules for identity documents (assumption A-09). Normalized document
 * numbers are upper case without spaces, hyphens, dots or slashes, so the same document typed in
 * different ways yields the same blind index.
 */
public final class IdentityDocuments {

    /** Rwandan national ID: 16 digits. The internal structure/check digits are not validated (A-09). */
    private static final Pattern RWANDAN_NATIONAL_ID = Pattern.compile("^[0-9]{16}$");
    private static final Pattern PASSPORT = Pattern.compile("^[A-Z0-9]{5,20}$");
    private static final Pattern OTHER = Pattern.compile("^[A-Z0-9]{4,30}$");

    private IdentityDocuments() {
    }

    public static String normalizeNumber(String raw) {
        return raw == null ? "" : raw.toUpperCase(Locale.ROOT).replaceAll("[\\s\\-./]", "");
    }

    /** Null when valid, otherwise a message safe to show (it never echoes the number). */
    public static String formatProblem(IdentityDocumentType type, String issuingCountry, String normalizedNumber) {
        if (type == IdentityDocumentType.NATIONAL_ID && "RWA".equals(issuingCountry)) {
            return RWANDAN_NATIONAL_ID.matcher(normalizedNumber).matches()
                    ? null : "A Rwandan national ID number has 16 digits.";
        }
        if (type == IdentityDocumentType.PASSPORT) {
            return PASSPORT.matcher(normalizedNumber).matches()
                    ? null : "A passport number has 5 to 20 letters or digits.";
        }
        return OTHER.matcher(normalizedNumber).matches()
                ? null : "The document number must have 4 to 30 letters or digits.";
    }

    /** Input of the document blind index: type, issuing country and number identify one document. */
    public static String indexInput(IdentityDocumentType type, String issuingCountry, String normalizedNumber) {
        return type.name() + "|" + issuingCountry + "|" + normalizedNumber;
    }

    public static String last4(String normalizedNumber) {
        return normalizedNumber.substring(Math.max(0, normalizedNumber.length() - 4));
    }

    /** Collapses whitespace; keeps the name as written (accents, case) for display. */
    public static String cleanName(String name) {
        return name == null ? "" : name.strip().replaceAll("\\s+", " ");
    }

    /** Case-, accent- and punctuation-insensitive form used to compare names. */
    public static String comparableName(String name) {
        if (name == null) {
            return "";
        }
        String stripped = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return stripped.toUpperCase(Locale.ROOT).replaceAll("[^A-Z ]", " ").replaceAll("\\s+", " ").strip();
    }
}
