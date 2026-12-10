package rw.ragis.accommodation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import rw.ragis.accommodation.internal.domain.FacilityLicense;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.accommodation.internal.domain.LicenseVerificationStatus;
import rw.ragis.shared.error.BusinessRuleException;

class FacilityDomainTest {

    @Test
    void lifecycleTransitions() {
        assertThat(FacilityStatus.PENDING_VERIFICATION.canTransitionTo(FacilityStatus.ACTIVE)).isTrue();
        assertThat(FacilityStatus.PENDING_VERIFICATION.canTransitionTo(FacilityStatus.SUSPENDED)).isFalse();
        assertThat(FacilityStatus.ACTIVE.canTransitionTo(FacilityStatus.SUSPENDED)).isTrue();
        assertThat(FacilityStatus.SUSPENDED.canTransitionTo(FacilityStatus.ACTIVE)).isTrue();
        assertThat(FacilityStatus.REJECTED.canTransitionTo(FacilityStatus.PENDING_VERIFICATION)).isTrue();
        for (FacilityStatus target : FacilityStatus.values()) {
            assertThat(FacilityStatus.CLOSED.canTransitionTo(target)).isFalse();
        }
    }

    @Test
    void licenceValidityRequiresVerificationAndDateRange() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        FacilityLicense license = new FacilityLicense(UUID.randomUUID(), "OPERATING", "L-1", "Authority",
                today.minusYears(1), today.plusYears(1), "actor");
        assertThat(license.isValidOn(today)).isFalse();
        license.decide(LicenseVerificationStatus.VERIFIED, null, "verifier");
        assertThat(license.isValidOn(today)).isTrue();
        assertThat(license.isValidOn(today.plusYears(2))).isFalse();
        assertThatThrownBy(() -> license.decide(LicenseVerificationStatus.REJECTED, null, "verifier"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void licenceRejectsInvertedDates() {
        assertThatThrownBy(() -> new FacilityLicense(UUID.randomUUID(), "OPERATING", "L-2", "Authority",
                LocalDate.of(2026, 1, 1), LocalDate.of(2025, 1, 1), "actor"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
