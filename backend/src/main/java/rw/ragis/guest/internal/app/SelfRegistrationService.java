package rw.ragis.guest.internal.app;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import rw.ragis.accommodation.FacilityDirectory;
import rw.ragis.accommodation.FacilityDirectory.PublicFacility;
import rw.ragis.accommodation.FacilityWorkplaces;
import rw.ragis.accommodation.FacilityWorkplaces.Workplace;
import rw.ragis.audit.AuditEntry;
import rw.ragis.audit.AuditRecorder;
import rw.ragis.guest.internal.app.GuestService.Contact;
import rw.ragis.guest.internal.app.GuestService.GuestIdentity;
import rw.ragis.guest.internal.app.GuestService.Registration;
import rw.ragis.guest.internal.domain.RegistrationLink;
import rw.ragis.guest.internal.domain.RegistrationLinkRepository;
import rw.ragis.guest.internal.domain.RegistrationSession;
import rw.ragis.guest.internal.domain.RegistrationSessionRepository;
import rw.ragis.guest.internal.domain.SelfRegistration;
import rw.ragis.guest.internal.domain.SelfRegistrationRepository;
import rw.ragis.guest.internal.domain.Sex;
import rw.ragis.integration.IdentityDocumentType;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.shared.crypto.PersonalDataProtector;
import rw.ragis.shared.error.BusinessRuleException;
import rw.ragis.shared.error.ConflictException;
import rw.ragis.shared.error.FieldValidationException;
import rw.ragis.shared.error.ForbiddenException;
import rw.ragis.shared.error.NotFoundException;
import rw.ragis.shared.ratelimit.RateLimiter;
import tools.jackson.databind.json.JsonMapper;

/**
 * QR self-registration (master prompt section 8).
 *
 * <ul>
 *   <li>Each facility has at most one ACTIVE registration link; the manager generates, regenerates
 *       (revoking the old QR) or revokes it.</li>
 *   <li>Scanning the QR opens a short session that identifies the facility only. The guest submits
 *       their details once per session; they are stored encrypted and wait for reception.</li>
 *   <li>Nothing a guest submits is checked against identity services or matched with existing
 *       guest records until reception accepts it after seeing the physical document, so the public
 *       form cannot be used to probe who stays where or whose details match a document.</li>
 *   <li>Accepted, rejected and expired submissions keep their row but lose their personal data.</li>
 * </ul>
 */
@Service
public class SelfRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(SelfRegistrationService.class);

    static final String POLICY_SESSION = "self-registration-session";
    static final String POLICY_SUBMIT = "self-registration-submit";

    /** The submitted details, serialised into the encrypted payload. */
    public record Submission(IdentityDocumentType documentType, String issuingCountry, String documentNumber,
                             String givenNames, String surname, LocalDate dateOfBirth, Sex sex, String nationality,
                             String phone, String email) {

        GuestIdentity identity() {
            return new GuestIdentity(documentType, issuingCountry, documentNumber, givenNames, surname, dateOfBirth,
                    sex, nationality);
        }

        Contact contact() {
            return new Contact(phone, email);
        }

        @Override
        public String toString() {
            return "Submission[" + documentType + ", " + issuingCountry + "]";
        }
    }

    public record LinkState(RegistrationLink link, String token) {
    }

    public record OpenedSession(UUID sessionId, String secret, Instant expiresAt, PublicFacility facility,
                                String consentVersion) {
    }

    public record Receipt(String reference, SelfRegistration.Status status, Instant expiresAt, String facilityName) {
    }

    public record QueueItem(SelfRegistration registration, Submission submission) {
    }

    private final RegistrationLinkRepository links;
    private final RegistrationSessionRepository sessions;
    private final SelfRegistrationRepository registrations;
    private final RegistrationTokens tokens;
    private final SelfRegistrationProperties properties;
    private final FacilityDirectory directory;
    private final FacilityWorkplaces workplaces;
    private final GuestService guests;
    private final PersonalDataProtector protector;
    private final JsonMapper json;
    private final RateLimiter rateLimiter;
    private final CurrentUser currentUser;
    private final AuditRecorder audit;
    private final TransactionTemplate tx;

    SelfRegistrationService(RegistrationLinkRepository links, RegistrationSessionRepository sessions,
                            SelfRegistrationRepository registrations, RegistrationTokens tokens,
                            SelfRegistrationProperties properties, FacilityDirectory directory,
                            FacilityWorkplaces workplaces, GuestService guests, PersonalDataProtector protector,
                            JsonMapper json, RateLimiter rateLimiter, CurrentUser currentUser, AuditRecorder audit,
                            TransactionTemplate tx) {
        this.links = links;
        this.sessions = sessions;
        this.registrations = registrations;
        this.tokens = tokens;
        this.properties = properties;
        this.directory = directory;
        this.workplaces = workplaces;
        this.guests = guests;
        this.protector = protector;
        this.json = json;
        this.rateLimiter = rateLimiter;
        this.currentUser = currentUser;
        this.audit = audit;
        this.tx = tx;
    }

    // ---- QR link management (facility staff; changes by the manager) -------------------------------

    @Transactional(readOnly = true)
    public Optional<LinkState> currentLink(UUID facilityId) {
        staff(facilityId, "REGISTRATION_LINK_VIEW");
        return links.findByFacilityIdAndStatus(facilityId, RegistrationLink.Status.ACTIVE)
                .map(l -> new LinkState(l, tokens.tokenFor(l.getId())));
    }

    @Transactional(readOnly = true)
    public List<RegistrationLink> linkHistory(UUID facilityId) {
        staff(facilityId, "REGISTRATION_LINK_VIEW");
        return links.findTop10ByFacilityIdOrderByCreatedAtDesc(facilityId);
    }

    /** Creates the facility's QR link, revoking the current one (old printed codes stop working). */
    @Transactional
    public LinkState generateLink(UUID facilityId) {
        RagisPrincipal actor = manager(facilityId, "REGISTRATION_LINK_GENERATE");
        boolean replaced = links.findByFacilityIdAndStatus(facilityId, RegistrationLink.Status.ACTIVE).map(old -> {
            old.revoke("Replaced by a new QR code", actor.subject());
            links.saveAndFlush(old);
            return true;
        }).orElse(false);
        RegistrationLink link = links.saveAndFlush(new RegistrationLink(facilityId, actor.subject()));
        audit.record(AuditEntry.success("REGISTRATION_LINK_GENERATED", "REGISTRATION_LINK", link.getId(), facilityId,
                Map.of("replacedPrevious", replaced)));
        return new LinkState(link, tokens.tokenFor(link.getId()));
    }

    @Transactional
    public void revokeLink(UUID facilityId, String reason) {
        RagisPrincipal actor = manager(facilityId, "REGISTRATION_LINK_REVOKE");
        RegistrationLink link = links.findByFacilityIdAndStatus(facilityId, RegistrationLink.Status.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("registration-link.none-active",
                        "This facility has no active QR code."));
        link.revoke(reason.strip(), actor.subject());
        audit.record(AuditEntry.success("REGISTRATION_LINK_REVOKED", "REGISTRATION_LINK", link.getId(), facilityId,
                Map.of()));
    }

    // ---- Public flow (no account) ---------------------------------------------------------------

    /** Scanning the QR: identifies the facility and opens a short registration session. */
    @Transactional
    public OpenedSession openSession(String token) {
        RegistrationLink link = tokens.linkOf(token).flatMap(links::findById).filter(RegistrationLink::isActive)
                .orElseThrow(() -> new NotFoundException("registration link"));
        rateLimiter.acquire(POLICY_SESSION, link.getId().toString());
        PublicFacility facility = directory.publicInfo(link.getFacilityId())
                .filter(PublicFacility::operational)
                .orElseThrow(() -> new BusinessRuleException("self-registration.closed",
                        "Online registration is not open at this facility. Please register at reception."));
        String secret = tokens.newSecret();
        RegistrationSession session = sessions.save(new RegistrationSession(link.getId(), link.getFacilityId(),
                RegistrationTokens.hash(secret), Instant.now().plus(Duration.ofMinutes(properties.sessionMinutes()))));
        audit.record(AuditEntry.success("SELF_REGISTRATION_SESSION_OPENED", "REGISTRATION_LINK", link.getId(),
                link.getFacilityId(), Map.of()));
        return new OpenedSession(session.getId(), secret, session.getExpiresAt(), facility, properties.consentVersion());
    }

    /** One submission per session; the details wait, encrypted, for reception. */
    public Receipt submit(UUID sessionId, String secret, String consentVersion, Submission input) {
        RegistrationSession session = sessions.findById(sessionId)
                .filter(s -> RegistrationTokens.matches(secret, s.getSecretHash()))
                .orElseThrow(() -> new NotFoundException("registration session"));
        rateLimiter.acquire(POLICY_SUBMIT, session.getLinkId().toString());
        if (session.getSubmittedAt() != null) {
            throw new ConflictException("self-registration.already-submitted",
                    "These details were already submitted. Show your reference number at reception.");
        }
        if (session.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessRuleException("self-registration.session-expired",
                    "This registration page has expired. Scan the QR code again.");
        }
        if (!properties.consentVersion().equals(consentVersion)) {
            throw new FieldValidationException("consent", "Read and accept the privacy notice to continue.");
        }
        GuestIdentity identity = guests.validated(input.identity());
        Contact contact = GuestService.validatedContact(input.contact());
        Submission clean = new Submission(identity.documentType(), identity.issuingCountry(), identity.documentNumber(),
                identity.givenNames(), identity.surname(), identity.dateOfBirth(), identity.sex(),
                identity.nationality(), contact.phone(), contact.email());

        return tx.execute(status -> {
            RegistrationLink link = links.findById(session.getLinkId()).filter(RegistrationLink::isActive)
                    .orElseThrow(() -> new BusinessRuleException("self-registration.closed",
                            "This QR code is no longer valid. Please register at reception."));
            PublicFacility facility = directory.publicInfo(link.getFacilityId()).filter(PublicFacility::operational)
                    .orElseThrow(() -> new BusinessRuleException("self-registration.closed",
                            "Online registration is not open at this facility. Please register at reception."));
            RegistrationSession locked = sessions.findById(sessionId).orElseThrow();
            if (locked.getSubmittedAt() != null) {
                throw new ConflictException("self-registration.already-submitted",
                        "These details were already submitted. Show your reference number at reception.");
            }
            locked.markSubmitted();
            sessions.saveAndFlush(locked);
            UUID id = SelfRegistration.newId();
            SelfRegistration saved = saveWithUniqueReference(id, link, sessionId, clean, consentVersion, secret);
            audit.record(AuditEntry.success("SELF_REGISTRATION_SUBMITTED", "SELF_REGISTRATION", saved.getId(),
                    link.getFacilityId(), Map.of("documentType", clean.documentType().name())));
            return new Receipt(saved.getReference(), saved.getStatus(), saved.getExpiresAt(), facility.name());
        });
    }

    /** Status for the guest's own device: reference plus the session secret it holds. No personal data. */
    @Transactional(readOnly = true)
    public Receipt status(String reference, String secret) {
        SelfRegistration r = registrations.findByReference(reference == null ? "" : reference.strip().toUpperCase())
                .filter(x -> RegistrationTokens.matches(secret, x.getStatusSecretHash()))
                .orElseThrow(() -> new NotFoundException("registration"));
        SelfRegistration.Status shown = r.isExpired(Instant.now()) ? SelfRegistration.Status.EXPIRED : r.getStatus();
        String facility = directory.publicInfo(r.getFacilityId()).map(PublicFacility::name).orElse(null);
        return new Receipt(r.getReference(), shown, r.getExpiresAt(), facility);
    }

    // ---- Reception queue --------------------------------------------------------------------------

    @Transactional
    public Page<QueueItem> queue(UUID facilityId, SelfRegistration.Status status, Pageable pageable) {
        staff(facilityId, "SELF_REGISTRATIONS_VIEW");
        expireDue(facilityId);
        Page<SelfRegistration> page = registrations.findByFacilityIdAndStatus(facilityId, status, pageable);
        audit.record(AuditEntry.success("SELF_REGISTRATIONS_LISTED", "SELF_REGISTRATION", null, facilityId,
                Map.of("status", status.name(), "results", page.getNumberOfElements())));
        return page.map(r -> new QueueItem(r, r.isPending() ? read(r) : null));
    }

    @Transactional
    public long pendingCount(UUID facilityId) {
        staff(facilityId, "SELF_REGISTRATIONS_VIEW");
        expireDue(facilityId);
        return registrations.countByFacilityIdAndStatus(facilityId, SelfRegistration.Status.PENDING);
    }

    @Transactional
    public QueueItem get(UUID facilityId, UUID id) {
        staff(facilityId, "SELF_REGISTRATION_VIEW");
        expireDue(facilityId);
        SelfRegistration r = registrations.findByIdAndFacilityId(id, facilityId)
                .orElseThrow(() -> new NotFoundException("registration"));
        audit.record(AuditEntry.success("SELF_REGISTRATION_VIEWED", "SELF_REGISTRATION", id, facilityId, Map.of()));
        return new QueueItem(r, r.isPending() ? read(r) : null);
    }

    /**
     * Reception has checked the physical document. The (possibly corrected) details are registered
     * through the normal guest registration, which verifies the identity and links an existing
     * record when the document is already known.
     */
    public Registration accept(UUID facilityId, UUID id, long expectedVersion, Submission checked) {
        RagisPrincipal actor = staff(facilityId, "SELF_REGISTRATION_ACCEPT");
        tx.executeWithoutResult(status -> pending(facilityId, id, expectedVersion));
        Registration registration = guests.register(facilityId, checked.identity(), checked.contact());
        tx.executeWithoutResult(status -> {
            SelfRegistration r = pending(facilityId, id, expectedVersion);
            r.accept(registration.guest().getId(), actor.subject());
            registrations.saveAndFlush(r);
            audit.record(AuditEntry.success("SELF_REGISTRATION_ACCEPTED", "SELF_REGISTRATION", id, facilityId,
                    Map.of("guestCreated", registration.created())));
        });
        return registration;
    }

    @Transactional
    public SelfRegistration reject(UUID facilityId, UUID id, long expectedVersion, String reason) {
        RagisPrincipal actor = staff(facilityId, "SELF_REGISTRATION_REJECT");
        SelfRegistration r = pending(facilityId, id, expectedVersion);
        r.reject(reason.strip(), actor.subject());
        audit.record(AuditEntry.success("SELF_REGISTRATION_REJECTED", "SELF_REGISTRATION", id, facilityId, Map.of()));
        return r;
    }

    /** Expires overdue submissions everywhere and clears their personal data. */
    @Scheduled(fixedDelayString = "${ragis.self-registration.expiry-check-ms:600000}", initialDelay = 60_000)
    public void expireOverdue() {
        int expired = 0;
        List<SelfRegistration> due;
        do {
            due = tx.execute(status -> {
                List<SelfRegistration> batch = registrations.findTop200ByStatusAndExpiresAtBefore(
                        SelfRegistration.Status.PENDING, Instant.now());
                batch.forEach(SelfRegistration::expire);
                registrations.saveAll(batch);
                return batch;
            });
            expired += due.size();
        } while (due.size() == 200);
        if (expired > 0) {
            log.info("Expired {} self-registrations and cleared their personal data", expired);
        }
    }

    // ---- Helpers --------------------------------------------------------------------------------

    private void expireDue(UUID facilityId) {
        registrations.findTop200ByStatusAndExpiresAtBefore(SelfRegistration.Status.PENDING, Instant.now()).stream()
                .filter(r -> r.getFacilityId().equals(facilityId)).forEach(SelfRegistration::expire);
    }

    private SelfRegistration pending(UUID facilityId, UUID id, long expectedVersion) {
        SelfRegistration r = registrations.findByIdAndFacilityId(id, facilityId)
                .orElseThrow(() -> new NotFoundException("registration"));
        if (r.getVersion() == null || r.getVersion() != expectedVersion) {
            throw new ConflictException("self-registration.stale",
                    "This registration was changed by someone else. Reload and try again.");
        }
        if (r.isExpired(Instant.now())) {
            r.expire();
            registrations.saveAndFlush(r);
        }
        if (!r.isPending()) {
            throw new BusinessRuleException("self-registration.closed-item", "This registration is no longer waiting.");
        }
        return r;
    }

    private SelfRegistration saveWithUniqueReference(UUID id, RegistrationLink link, UUID sessionId, Submission clean,
                                                     String consentVersion, String secret) {
        String payload = protector.encrypt(json.writeValueAsString(clean), payloadContext(id));
        for (int attempt = 0; ; attempt++) {
            String reference = tokens.newReference();
            if (registrations.findByReference(reference).isPresent()) {
                if (attempt < 5) {
                    continue;
                }
                throw new IllegalStateException("Could not allocate a unique registration reference");
            }
            try {
                return registrations.saveAndFlush(new SelfRegistration(id, reference, link.getFacilityId(),
                        link.getId(), sessionId, clean.documentType(), payload, consentVersion,
                        Instant.now().plus(Duration.ofHours(properties.pendingHours())),
                        RegistrationTokens.hash(secret)));
            } catch (DataIntegrityViolationException e) {
                if (attempt >= 5) {
                    throw e;
                }
            }
        }
    }

    private Submission read(SelfRegistration r) {
        return json.readValue(protector.decrypt(r.getPayloadEnc(), payloadContext(r.getId())), Submission.class);
    }

    private static String payloadContext(UUID id) {
        return "identity.self_registrations:" + id + ":payload";
    }

    private RagisPrincipal staff(UUID facilityId, String action) {
        RagisPrincipal actor = currentUser.get();
        workplace(actor, facilityId, action);
        return actor;
    }

    private RagisPrincipal manager(UUID facilityId, String action) {
        RagisPrincipal actor = currentUser.get();
        if (!workplace(actor, facilityId, action).manager()) {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, facilityId));
            throw new ForbiddenException("self-registration.manager-only", "Only the facility manager may do this.");
        }
        return actor;
    }

    private Workplace workplace(RagisPrincipal actor, UUID facilityId, String action) {
        return workplaces.workplace(actor, facilityId).orElseThrow(() -> {
            audit.recordIndependently(AuditEntry.denied(action, "FACILITY", facilityId, null));
            return new NotFoundException("facility");
        });
    }
}
