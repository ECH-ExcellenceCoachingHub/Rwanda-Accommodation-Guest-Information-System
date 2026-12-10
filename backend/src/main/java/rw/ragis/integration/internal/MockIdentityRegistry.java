package rw.ragis.integration.internal;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.integration.IdentityVerificationRequest;
import rw.ragis.integration.IdentityVerificationResult;
import rw.ragis.integration.IdentityVerificationResult.Outcome;
import rw.ragis.integration.IdentityVerifier;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Development/test identity service backed by a synthetic dataset on the classpath. Every record is
 * fictional, every result is labelled with a {@code MOCK_*} source, and the document number
 * {@code unavailableNumber} simulates an outage.
 */
class MockIdentityRegistry implements IdentityVerifier {

    record SyntheticIdentity(IdentityDocumentType documentType, String issuingCountry, String documentNumber,
                             String givenNames, String surname, LocalDate dateOfBirth) {
    }

    private final String provider;
    private final String source;
    private final String unavailableNumber;
    private final Map<String, SyntheticIdentity> records;

    MockIdentityRegistry(JsonMapper json, String dataset, String provider, String source, String unavailableNumber) {
        this.provider = provider;
        this.source = source;
        this.unavailableNumber = unavailableNumber;
        try (InputStream in = getClass().getResourceAsStream(dataset)) {
            if (in == null) {
                throw new IllegalStateException("Synthetic identity dataset missing from classpath: " + dataset);
            }
            List<SyntheticIdentity> list = json.readValue(in, new TypeReference<List<SyntheticIdentity>>() {
            });
            this.records = list.stream().collect(Collectors.toUnmodifiableMap(MockIdentityRegistry::key, Function.identity()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String key(SyntheticIdentity r) {
        return key(r.documentType(), r.issuingCountry(), r.documentNumber());
    }

    private static String key(IdentityDocumentType type, String country, String number) {
        return type + "|" + country + "|" + number;
    }

    @Override
    public IdentityVerificationResult verify(IdentityVerificationRequest request) {
        if (unavailableNumber.equals(request.documentNumber())) {
            return new IdentityVerificationResult(Outcome.UNAVAILABLE, provider, source);
        }
        SyntheticIdentity record = records.get(key(request.documentType(), request.issuingCountry(),
                request.documentNumber()));
        if (record == null) {
            return new IdentityVerificationResult(Outcome.NOT_FOUND, provider, source);
        }
        boolean matches = normalizeName(record.givenNames()).equals(normalizeName(request.givenNames()))
                && normalizeName(record.surname()).equals(normalizeName(request.surname()))
                && record.dateOfBirth().equals(request.dateOfBirth());
        return new IdentityVerificationResult(matches ? Outcome.VERIFIED : Outcome.MISMATCH, provider, source);
    }

    /** Case-, accent- and punctuation-insensitive comparison form. */
    static String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        String stripped = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return stripped.toUpperCase(Locale.ROOT).replaceAll("[^A-Z ]", " ").replaceAll("\\s+", " ").strip();
    }
}
