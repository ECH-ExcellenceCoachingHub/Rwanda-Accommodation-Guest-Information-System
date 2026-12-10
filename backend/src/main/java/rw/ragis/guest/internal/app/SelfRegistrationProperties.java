package rw.ragis.guest.internal.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * QR self-registration settings.
 *
 * @param signingKey     base64 of 32 random bytes; signs QR tokens. Required: the application does
 *                       not start without it. Rotating it invalidates every printed QR code.
 * @param sessionMinutes how long a scanned QR session accepts a submission
 * @param pendingHours   how long a submission waits for reception before it expires and its
 *                       personal data is cleared
 * @param consentVersion version of the privacy notice the guest must accept; change it whenever
 *                       the notice text changes
 */
@ConfigurationProperties("ragis.self-registration")
public record SelfRegistrationProperties(String signingKey, Integer sessionMinutes, Integer pendingHours,
                                         String consentVersion) {

    public SelfRegistrationProperties {
        sessionMinutes = sessionMinutes == null ? 30 : sessionMinutes;
        pendingHours = pendingHours == null ? 24 : pendingHours;
        consentVersion = consentVersion == null || consentVersion.isBlank() ? "2026-12-v1" : consentVersion;
        if (sessionMinutes < 5 || sessionMinutes > 240) {
            throw new IllegalStateException("ragis.self-registration.session-minutes must be between 5 and 240");
        }
        if (pendingHours < 1 || pendingHours > 168) {
            throw new IllegalStateException("ragis.self-registration.pending-hours must be between 1 and 168");
        }
    }
}
