package rw.ragis.guest.internal.app;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.accommodation.FacilityWorkplaces.Workplace;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditOutcome;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.audit.SecurityEventRecorder;
import rw.ragis.guest.internal.domain.FacilityGuest;
import rw.ragis.guest.internal.domain.FacilityGuestRepository;
import rw.ragis.guest.internal.domain.Guest;
import rw.ragis.guest.internal.domain.GuestRepository;
import rw.ragis.guest.internal.domain.IdentityVerificationRecord;
import rw.ragis.guest.internal.domain.IdentityVerificationRecordRepository;
import rw.ragis.guest.internal.domain.Sex;
import rw.ragis.guest.internal.domain.VerificationStatus;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.integration.IdentityVerificationRequest;
import rw.ragis.integration.IdentityVerificationResult;
import rw.ragis.integration.IdentityVerifier;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.shared.Ids;
import rw.ragis.shared.crypto.PersonalDataProtector;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.NotFoundException;
import rw.ragis.shared.ratelimit.RateLimiter;

/**
 * Guest registration and identity records for hotel staff.
 *
 * <p>Rules:
 * <ul>
 *   <li>Only staff currently assigned to the facility act on its guests; anything else is
 *       "not found" (and audited as denied).</li>
 *   <li>Guests are registered only at an ACTIVE facility.</li>
 *   <li>One record per identity document, found by keyed blind index. Presenting a known document
 *       links the existing record to the facility <em>only if</em> names and date of birth match;
 *       otherwise the request is refused without revealing the stored details, and the attempt is
 *       recorded as a security event.</li>
 *   <li>Verification calls the identity services outside the database transaction. Manually
 *       entered details stay UNVERIFIED unless a service confirms them.</li>
 * </ul>
 */
@Service
public class GuestService {

    static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");
    static final int MAX_AGE_YEARS = 130;

    public record GuestIdentity(IdentityDocumentType documentType, String issuingCountry, String documentNumber,
                                String givenNames, String surname, LocalDate dateOfBirth, Sex sex,
                                String nationality) {

        @Override
        public String toString() {
            return "GuestIdentity[" + documentType + ", " + issuingCountry + "]";
        }
    }

    public record Contact(String phone, String email) {

        @Override
        public String toString() {
            return "Contact[redacted]";
        }
    }

    static final String POLICY_REGISTRATION = "guest-registration";
    static final String POLICY_LOOKUP = "guest-lookup";
    static final String POLICY_VERIFICATION = "identity-verification";

    public record Registration(Guest guest, boolean created, IdentityVerificationResult verification) {
    }

    private final GuestRepository guests;
    private final FacilityGuestRepository links;
    private final IdentityVerificationRecordRepository verifications;
    private final FacilityWorkplaces workplaces;
    private final IdentityVerifier verifier;
    private final PersonalDataProtector protector;
    private final Countries countries;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final SecurityEventRecorder securityEvents;
    private final TransactionTemplate tx;
    private final RateLimiter rateLimiter;

    GuestService(GuestRepository guests, FacilityGuestRepository links,
                 IdentityVerificationRecordRepository verifications, FacilityWorkplaces workplaces,
                 IdentityVerifier verifier, PersonalDataProtector protector, Countries countries,
                 CurrentUser currentUser, AuditRecorder audit, SecurityEventRecorder securityEvents,
                 TransactionTemplate tx, RateLimiter rateLimiter) {
        this.guests = guests;
        this.links = links;
        this.verifications = verifications;
        this.workplaces = workplaces;
        this.verifier = verifier;
        this.protector = protector;
        this.countries = countries;
        this.currentUser = currentUser;
        this.audit = audit;
        this.securityEvents = securityEvents;
        this.tx = tx;
        this.rateLimiter = rateLimiter;
    }

    /**
     * Registration, lookups and re-verification can each be used to probe which documents exist
     * or which names belong to a document. Limits apply per user and facility (assumption A-15),
     * after the workplace check so out-of-scope callers are refused first.
     */
    private void limit(String policy, RagisPrincipal actor, UUID facilityId) {
        rateLimiter.acquire(policy, actor.subject() + "|" + facilityId);
    }

    // ---- Registration ---------------------------------------------------------------------------

    public Registration register(UUID facilityId, GuestIdentity input, Contact contact) {
        RagisPrincipal actor = currentUser.get();
        Workplace workplace = requireWorkplace(actor, facilityId, "GUEST_REGISTER");
        limit(POLICY_REGISTRATION, actor, facilityId);
        if (!workplace.operational()) {
            throw new BusinessRuleException("guest.facility-not-operational",
                    "Guests can only be registered at an active facility.");
        }
        GuestIdentity identity = validated(input);
        String number = IdentityDocuments.normalizeNumber(identity.documentNumber());
        String blindIndex = protector.blindIndex("guest-document",
                IdentityDocuments.indexInput(identity.documentType(), identity.issuingCountry(), number));

        Guest existing = guests.findByDocumentBlindIndex(blindIndex).orElse(null);
        if (existing != null) {
            return linkExisting(actor, facilityId, existing, identity);
        }

        IdentityVerificationResult verification = verifier.verify(verificationRequest(identity, number, blindIndex));
        return tx.execute(status -> {
            UUID id = Ids.newId();
            Guest guest = new Guest(id, identity.documentType(), identity.issuingCountry(),
                    protector.encrypt(number, documentContext(id)), IdentityDocuments.last4(number), blindIndex,
                    actor.subject());
            guest.setPersonalDetails(identity.givenNames(), identity.surname(), identity.dateOfBirth(),
                    identity.sex(), identity.nationality(), actor.subject());
            Contact clean = validatedContact(contact);
            guest.setContact(protector.encrypt(clean.phone(), phoneContext(id)),
                    protector.encrypt(clean.email(), emailContext(id)), actor.subject());
            guest.applyVerification(verification, actor.subject());
            guests.saveAndFlush(guest);
            links.save(new FacilityGuest(facilityId, id, actor.subject()));
            verifications.save(new IdentityVerificationRecord(id, facilityId, verification, actor.subject()));
            audit.record(AuditEntry.success("GUEST_REGISTERED", "GUEST", id, facilityId, Map.of(
                    "documentType", identity.documentType().name(),
                    "verificationOutcome", verification.outcome().name(),
                    "verificationSource", verification.source())));
            return new Registration(guest, true, verification);
        });
    }

    private Registration linkExisting(RagisPrincipal actor, UUID facilityId, Guest existing, GuestIdentity identity) {
        if (!sameIdentity(existing, identity)) {
            audit.recordIndependently(new AuditEntry("GUEST_IDENTITY_MISMATCH", "GUEST", existing.getId().toString(),
                    facilityId, AuditOutcome.DENIED, Map.of("documentType",
                    identity.documentType().name())));
            securityEvents.record(SecurityEventRecorder.Type.SCOPE_VIOLATION, SecurityEventRecorder.Severity.MEDIUM,
                    "Known identity document presented with different personal details at facility " + facilityId);
            throw new ConflictException("guest.identity-mismatch",
                    "A guest record already exists for this document with different personal details. "
                            + "Check the document; if the existing record is wrong, contact the platform administrator.");
        }
        IdentityVerificationResult verification = existing.getVerificationStatus() == VerificationStatus.VERIFIED
                ? null : verifier.verify(verificationRequest(identity,
                IdentityDocuments.normalizeNumber(identity.documentNumber()), existingIndex(existing)));
        return tx.execute(status -> {
            Guest guest = guests.findById(existing.getId()).orElseThrow(() -> new NotFoundException("guest"));
            FacilityGuest link = links.findByFacilityIdAndGuestId(facilityId, guest.getId())
                    .orElseGet(() -> new FacilityGuest(facilityId, guest.getId(), actor.subject()));
            link.touch();
            links.save(link);
            Map<String, Object> details = new HashMap<>();
            details.put("documentType", guest.getDocumentType().name());
            if (verification != null) {
                guest.applyVerification(verification, actor.subject());
                verifications.save(new IdentityVerificationRecord(guest.getId(), facilityId, verification,
                        actor.subject()));
                details.put("verificationOutcome", verification.outcome().name());
            }
            audit.record(AuditEntry.success("GUEST_LINKED", "GUEST", guest.getId(), facilityId, details));
            return new Registration(guest, false, verification);
        });
    }

    // ---- Queries ----------------------------------------------------------------------------------

    @Transactional
    public Page<Guest> search(UUID facilityId, String name, Pageable pageable) {
        RagisPrincipal actor = currentUser.get();
        requireWorkplace(actor, facilityId, "GUEST_SEARCH");
        limit(POLICY_LOOKUP, actor, facilityId);
        String pattern = name == null || name.isBlank() ? null
                : "%" + name.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                .replace("_", "\\_") + "%";
        Page<Guest> page = guests.findAtFacility(facilityId, pattern, pageable);
        // The search text may itself be personal data: only record that a name filter was used.
        audit.record(AuditEntry.success("GUEST_SEARCHED", "GUEST", null, facilityId, Map.of(
                "nameFilter", pattern != null, "results", page.getNumberOfElements())));
        return page;
    }

    /** Exact lookup of a document among the facility's guests (no cross-facility disclosure). */
    @Transactional
    public Guest findByDocument(UUID facilityId, IdentityDocumentType type, String issuingCountry, String number) {
        RagisPrincipal actor = currentUser.get();
        requireWorkplace(actor, facilityId, "GUEST_SEARCH");
        limit(POLICY_LOOKUP, actor, facilityId);
        String normalized = IdentityDocuments.normalizeNumber(number);
        String index = protector.blindIndex("guest-document",
                IdentityDocuments.indexInput(type, issuingCountry, normalized));
        Guest guest = guests.findByDocumentBlindIndex(index)
                .filter(g -> links.findByFacilityIdAndGuestId(facilityId, g.getId()).isPresent())
                .orElseThrow(() -> new NotFoundException("guest"));
        audit.record(AuditEntry.success("GUEST_LOOKED_UP_BY_DOCUMENT", "GUEST", guest.getId(), facilityId, Map.of()));
        return guest;
    }

    @Transactional
    public Guest view(UUID facilityId, UUID guestId) {
        Guest guest = getVisible(facilityId, guestId);
        audit.record(AuditEntry.success("GUEST_VIEWED", "GUEST", guestId, facilityId, Map.of()));
        return guest;
    }

    @Transactional
    public List<IdentityVerificationRecord> verificationHistory(UUID facilityId, UUID guestId) {
        getVisible(facilityId, guestId);
        return verifications.findByGuestIdOrderByRequestedAtDesc(guestId);
    }

    @Transactional
    public FacilityGuest link(UUID facilityId, UUID guestId) {
        getVisible(facilityId, guestId);
        return links.findByFacilityIdAndGuestId(facilityId, guestId).orElseThrow(() -> new NotFoundException("guest"));
    }

    // ---- Changes ----------------------------------------------------------------------------------

    @Transactional
    public Guest updateContact(UUID facilityId, UUID guestId, long expectedVersion, Contact contact) {
        RagisPrincipal actor = currentUser.get();
        Guest guest = getVisible(facilityId, guestId);
        requireVersion(guest, expectedVersion);
        Contact clean = validatedContact(contact);
        guest.setContact(protector.encrypt(clean.phone(), phoneContext(guestId)),
                protector.encrypt(clean.email(), emailContext(guestId)), actor.subject());
        reencryptIfRotated(guest);
        audit.record(AuditEntry.success("GUEST_CONTACT_UPDATED", "GUEST", guestId, facilityId, Map.of()));
        return guest;
    }

    /**
     * Corrects personal details of an unverified record (for example a typing error that made the
     * identity service report a mismatch), then verifies again. The document itself (type, country,
     * number) is the record's identity and cannot be changed; a verified record cannot be changed.
     */
    public Registration correctIdentity(UUID facilityId, UUID guestId, long expectedVersion, GuestIdentity input) {
        RagisPrincipal actor = currentUser.get();
        Guest current = tx.execute(status -> getVisible(facilityId, guestId));
        limit(POLICY_VERIFICATION, actor, facilityId);
        requireVersion(current, expectedVersion);
        if (current.getVerificationStatus() == VerificationStatus.VERIFIED) {
            throw new BusinessRuleException("guest.verified-immutable",
                    "These details were confirmed by an identity service and cannot be changed.");
        }
        GuestIdentity identity = validated(new GuestIdentity(current.getDocumentType(), current.getIssuingCountry(),
                decryptNumber(current), input.givenNames(), input.surname(), input.dateOfBirth(), input.sex(),
                input.nationality()));
        String number = IdentityDocuments.normalizeNumber(identity.documentNumber());
        IdentityVerificationResult verification = verifier.verify(verificationRequest(identity, number,
                existingIndex(current)));
        return tx.execute(status -> {
            Guest guest = guests.findById(guestId).orElseThrow(() -> new NotFoundException("guest"));
            requireVersion(guest, expectedVersion);
            guest.setPersonalDetails(identity.givenNames(), identity.surname(), identity.dateOfBirth(), identity.sex(),
                    identity.nationality(), actor.subject());
            guest.applyVerification(verification, actor.subject());
            reencryptIfRotated(guest);
            verifications.save(new IdentityVerificationRecord(guestId, facilityId, verification, actor.subject()));
            audit.record(AuditEntry.success("GUEST_IDENTITY_CORRECTED", "GUEST", guestId, facilityId, Map.of(
                    "verificationOutcome", verification.outcome().name())));
            return new Registration(guest, false, verification);
        });
    }

    /** Verifies again, e.g. after the identity service was unavailable. */
    public Registration reverify(UUID facilityId, UUID guestId) {
        RagisPrincipal actor = currentUser.get();
        Guest current = tx.execute(status -> getVisible(facilityId, guestId));
        limit(POLICY_VERIFICATION, actor, facilityId);
        if (current.getVerificationStatus() == VerificationStatus.VERIFIED) {
            throw new BusinessRuleException("guest.already-verified", "This guest's identity is already verified.");
        }
        GuestIdentity identity = new GuestIdentity(current.getDocumentType(), current.getIssuingCountry(),
                decryptNumber(current), current.getGivenNames(), current.getSurname(), current.getDateOfBirth(),
                current.getSex(), current.getNationality());
        IdentityVerificationResult verification = verifier.verify(verificationRequest(identity,
                identity.documentNumber(), existingIndex(current)));
        return tx.execute(status -> {
            Guest guest = guests.findById(guestId).orElseThrow(() -> new NotFoundException("guest"));
            guest.applyVerification(verification, actor.subject());
            verifications.save(new IdentityVerificationRecord(guestId, facilityId, verification, actor.subject()));
            audit.record(AuditEntry.success("GUEST_VERIFICATION_REQUESTED", "GUEST", guestId, facilityId, Map.of(
                    "verificationOutcome", verification.outcome().name())));
            return new Registration(guest, false, verification);
        });
    }

    // ---- Decryption for display ---------------------------------------------------------------

    public Contact contactOf(Guest guest) {
        return new Contact(protector.decrypt(guest.getPhoneEncrypted(), phoneContext(guest.getId())),
                protector.decrypt(guest.getEmailEncrypted(), emailContext(guest.getId())));
    }

    // ---- Helpers --------------------------------------------------------------------------------

    private Workplace requireWorkplace(RagisPrincipal actor, UUID facilityId, String action) {
        return workplaces.workplace(actor, facilityId).orElseThrow(() -> {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, null));
            return new NotFoundException("facility");
        });
    }

    private Guest getVisible(UUID facilityId, UUID guestId) {
        RagisPrincipal actor = currentUser.get();
        requireWorkplace(actor, facilityId, "GUEST_ACCESS");
        if (links.findByFacilityIdAndGuestId(facilityId, guestId).isEmpty()) {
            audit.recordIndependently(AuditEntry.denied("GUEST_ACCESS", "GUEST", guestId, facilityId));
            throw new NotFoundException("guest");
        }
        return guests.findById(guestId).orElseThrow(() -> new NotFoundException("guest"));
    }

    private static void requireVersion(Guest guest, long expectedVersion) {
        if (guest.getVersion() == null || guest.getVersion() != expectedVersion) {
            throw new ConflictException("guest.stale", "This guest record was changed by someone else. Reload and try again.");
        }
    }

    /** Format and plausibility rules for identity details; also used for self-registration. */
    GuestIdentity validated(GuestIdentity in) {
        if (!countries.isKnown(in.issuingCountry())) {
            throw invalid("issuingCountry", "Unknown issuing country.");
        }
        if (!countries.isKnown(in.nationality())) {
            throw invalid("nationality", "Unknown nationality.");
        }
        String number = IdentityDocuments.normalizeNumber(in.documentNumber());
        String problem = IdentityDocuments.formatProblem(in.documentType(), in.issuingCountry(), number);
        if (problem != null) {
            throw invalid("documentNumber", problem);
        }
        LocalDate today = LocalDate.now(RWANDA);
        if (in.dateOfBirth().isAfter(today)) {
            throw invalid("dateOfBirth", "The date of birth cannot be in the future.");
        }
        if (in.dateOfBirth().isBefore(today.minusYears(MAX_AGE_YEARS))) {
            throw invalid("dateOfBirth", "Check the date of birth.");
        }
        String given = IdentityDocuments.cleanName(in.givenNames());
        String surname = IdentityDocuments.cleanName(in.surname());
        if (IdentityDocuments.comparableName(given).isEmpty() && IdentityDocuments.comparableName(surname).isEmpty()) {
            throw invalid("surname", "Enter the name as shown on the document.");
        }
        return new GuestIdentity(in.documentType(), in.issuingCountry(), number, given, surname, in.dateOfBirth(),
                in.sex(), in.nationality());
    }

    static Contact validatedContact(Contact contact) {
        if (contact == null) {
            return new Contact(null, null);
        }
        String phone = contact.phone() == null || contact.phone().isBlank() ? null
                : contact.phone().replaceAll("[\\s()-]", "");
        String email = contact.email() == null || contact.email().isBlank() ? null : contact.email().strip();
        return new Contact(phone, email);
    }

    private static FieldValidationException invalid(String field, String message) {
        return new FieldValidationException(field, message);
    }

    private static boolean sameIdentity(Guest guest, GuestIdentity identity) {
        return IdentityDocuments.comparableName(guest.getGivenNames())
                .equals(IdentityDocuments.comparableName(identity.givenNames()))
                && IdentityDocuments.comparableName(guest.getSurname())
                .equals(IdentityDocuments.comparableName(identity.surname()))
                && guest.getDateOfBirth().equals(identity.dateOfBirth());
    }

    private IdentityVerificationRequest verificationRequest(GuestIdentity identity, String normalizedNumber,
                                                            String blindIndex) {
        return new IdentityVerificationRequest(identity.documentType(), identity.issuingCountry(), normalizedNumber,
                identity.givenNames(), identity.surname(), identity.dateOfBirth(), blindIndex);
    }

    private String existingIndex(Guest guest) {
        return protector.blindIndex("guest-document", IdentityDocuments.indexInput(guest.getDocumentType(),
                guest.getIssuingCountry(), decryptNumber(guest)));
    }

    private String decryptNumber(Guest guest) {
        return protector.decrypt(guest.getDocumentNumberEncrypted(), documentContext(guest.getId()));
    }

    private void reencryptIfRotated(Guest guest) {
        if (protector.needsReencryption(guest.getDocumentNumberEncrypted())) {
            guest.reencryptDocumentNumber(protector.encrypt(decryptNumber(guest), documentContext(guest.getId())));
        }
        if (protector.needsReencryption(guest.getPhoneEncrypted()) || protector.needsReencryption(guest.getEmailEncrypted())) {
            Contact contact = contactOf(guest);
            guest.setContact(protector.encrypt(contact.phone(), phoneContext(guest.getId())),
                    protector.encrypt(contact.email(), emailContext(guest.getId())), currentUser.get().subject());
        }
    }

    static String documentContext(UUID id) {
        return "identity.guests.document_number:" + id;
    }

    static String phoneContext(UUID id) {
        return "identity.guests.phone:" + id;
    }

    static String emailContext(UUID id) {
        return "identity.guests.email:" + id;
    }
}
