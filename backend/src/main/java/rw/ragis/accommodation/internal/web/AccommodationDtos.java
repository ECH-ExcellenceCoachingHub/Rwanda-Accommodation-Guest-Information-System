package rw.ragis.accommodation.internal.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import rw.ragis.accommodation.internal.domain.Facility.FacilityProfile;
import rw.ragis.accommodation.internal.domain.FacilityRole;
import rw.ragis.accommodation.internal.domain.FacilityStatus;
import rw.ragis.accommodation.internal.domain.LicenseVerificationStatus;

/** Request and response contracts of the accommodation registry API. */
final class AccommodationDtos {

    static final String TIN_PATTERN = "^[0-9]{9}$";
    static final String PHONE_PATTERN = "^\\+?[0-9][0-9 ]{6,19}$";

    private AccommodationDtos() {
    }

    // ---- Requests --------------------------------------------------------------------------

    record RegisterBusinessRequest(
            @NotBlank @Pattern(regexp = TIN_PATTERN, message = "must be a 9-digit TIN") String tin,
            @Size(max = 255) String legalName,
            @Size(max = 255) String tradingName,
            @Email @Size(max = 254) String contactEmail,
            @Pattern(regexp = PHONE_PATTERN, message = "must be a valid phone number") String contactPhone,
            @Size(max = 255) String postalAddress) {
    }

    record FacilityProfileRequest(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 32) String categoryCode,
            @NotBlank @Size(max = 4) String districtCode,
            @NotBlank @Size(max = 64) String sector,
            @Size(max = 64) String cell,
            @Size(max = 255) String streetAddress,
            @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
            @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
            @Min(1) @Max(10_000) int declaredRoomCount,
            @Min(1) @Max(50_000) int declaredBedCapacity,
            @NotBlank @Size(max = 200) String managerName,
            @NotBlank @Pattern(regexp = PHONE_PATTERN, message = "must be a valid phone number") String managerPhone,
            @Email @Size(max = 254) String managerEmail) {

        FacilityProfile toProfile() {
            return new FacilityProfile(name.strip(), categoryCode, districtCode, sector.strip(), blank(cell),
                    blank(streetAddress), latitude, longitude, declaredRoomCount, declaredBedCapacity,
                    managerName.strip(), managerPhone.strip(), blank(managerEmail));
        }
    }

    record UpdateFacilityRequest(@NotNull Long version, @NotNull @Valid FacilityProfileRequest profile) {
    }

    record StatusTransitionRequest(@NotNull FacilityStatus targetStatus,
                                   @NotBlank @Size(min = 5, max = 1000) String reason) {
    }

    record SubmitLicenseRequest(
            @NotBlank @Size(max = 64) String licenseType,
            @NotBlank @Size(max = 64) String licenseNumber,
            @NotBlank @Size(max = 128) String issuingAuthority,
            @NotNull @PastOrPresent LocalDate issuedOn,
            LocalDate expiresOn) {
    }

    record LicenseDecisionRequest(@NotNull LicenseVerificationStatus decision, @Size(max = 1000) String note) {
    }

    record AssignStaffRequest(
            @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9-]+$", message = "must be an OIDC subject id")
            String userSubject,
            @NotBlank @Size(max = 200) String displayName,
            @NotNull FacilityRole facilityRole) {
    }

    // ---- Responses -------------------------------------------------------------------------

    record TaxpayerView(String tin, String legalName, String tradingName, String taxpayerStatus, LocalDate registeredOn) {
    }

    record TinLookupResponse(String status, String source, boolean syntheticData, TaxpayerView taxpayer,
                             boolean alreadyRegistered, String notice) {
    }

    record BusinessView(UUID id, String tin, String legalName, String tradingName, String tinVerificationStatus,
                        String registrySource, boolean syntheticRegistryData, String registryTaxpayerStatus,
                        Instant registryCheckedAt, String contactEmail, String contactPhone, String postalAddress,
                        Instant createdAt, Long version) {
    }

    record BusinessSummary(UUID id, String tin, String legalName, String tradingName) {
    }

    record AddressView(String districtCode, String districtName, String provinceCode, String provinceName,
                       String sector, String cell, String streetAddress) {
    }

    record LocationView(BigDecimal latitude, BigDecimal longitude) {
    }

    record ManagerView(String name, String phone, String email) {
    }

    record FacilityView(UUID id, String facilityCode, String name, String categoryCode, String categoryName,
                        FacilityStatus status, BusinessSummary business, AddressView address, LocationView location,
                        int declaredRoomCount, int declaredBedCapacity, ManagerView manager, Instant createdAt,
                        Instant updatedAt, Long version) {
    }

    record StatusChangeView(UUID id, FacilityStatus fromStatus, FacilityStatus toStatus, String reason,
                            String changedBy, String changedByInstitution, Instant changedAt) {
    }

    record LicenseView(UUID id, String licenseType, String licenseNumber, String issuingAuthority, LocalDate issuedOn,
                       LocalDate expiresOn, LicenseVerificationStatus verificationStatus, String verificationNote,
                       Instant submittedAt, Instant verifiedAt, boolean currentlyValid) {
    }

    record StaffView(UUID id, String userSubject, String displayName, FacilityRole facilityRole, boolean active,
                     Instant grantedAt, Instant revokedAt) {
    }

    record DistrictView(String code, String name, String provinceCode, String provinceName) {
    }

    record CategoryView(String code, String name, String description) {
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
