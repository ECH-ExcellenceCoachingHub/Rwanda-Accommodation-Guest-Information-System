package rw.ragis.guest.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.guest.internal.app.Countries;
import rw.ragis.guest.internal.app.GuestService.Registration;
import rw.ragis.guest.internal.app.SelfRegistrationService;
import rw.ragis.guest.internal.app.SelfRegistrationService.OpenedSession;
import rw.ragis.guest.internal.app.SelfRegistrationService.QueueItem;
import rw.ragis.guest.internal.app.SelfRegistrationService.Receipt;
import rw.ragis.guest.internal.app.SelfRegistrationService.Submission;
import rw.ragis.guest.internal.domain.SelfRegistration;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.AcceptRequest;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.AcceptedView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.LinkHistoryView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.OpenSessionRequest;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.PendingCountView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.PublicFacilityView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.QueueItemView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.ReceiptView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.RegistrationLinkView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.RejectRequest;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.RevokeLinkRequest;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.SessionView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.StatusRequest;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.SubmissionView;
import rw.ragis.guest.internal.web.SelfRegistrationDtos.SubmitRequest;
import rw.ragis.shared.web.PageResponse;
import rw.ragis.shared.web.SortPolicy;

/** QR self-registration: the public guest flow (no account) and the reception side. */
class SelfRegistrationController {

    private SelfRegistrationController() {
    }

    /** Public endpoints: reachable without sign-in, rate-limited, and they never return stored guest data. */
    @RestController
    @Tag(name = "Guest self-registration (public)")
    static class Public {

        private final SelfRegistrationService service;
        private final Countries countries;

        Public(SelfRegistrationService service, Countries countries) {
            this.service = service;
            this.countries = countries;
        }

        @GetMapping("/api/v1/public/reference/countries")
        @Operation(summary = "ISO 3166 countries for the guest form (non-sensitive reference data)")
        List<GuestDtos.CountryView> countries() {
            return countries.all().stream().map(c -> new GuestDtos.CountryView(c.code(), c.name())).toList();
        }

        @PostMapping("/api/v1/public/registration/sessions")
        @ResponseStatus(HttpStatus.CREATED)
        @Operation(summary = "Open a registration session from a scanned QR token; identifies the facility only")
        SessionView open(@Valid @RequestBody OpenSessionRequest request) {
            OpenedSession s = service.openSession(request.token());
            return new SessionView(s.sessionId(), s.secret(), s.expiresAt(), new PublicFacilityView(s.facility().name(),
                    s.facility().facilityCode(), s.facility().districtName()), s.consentVersion());
        }

        @PostMapping("/api/v1/public/registration/sessions/{sessionId}/submission")
        @ResponseStatus(HttpStatus.CREATED)
        @Operation(summary = "Submit the guest's details once; they wait for reception to check the document")
        ReceiptView submit(@PathVariable UUID sessionId, @Valid @RequestBody SubmitRequest request) {
            return receipt(service.submit(sessionId, request.secret(), request.consentVersion(),
                    request.details().toSubmission()));
        }

        @PostMapping("/api/v1/public/registration/status")
        @Operation(summary = "Status of a submission, for the device that submitted it (reference + secret)")
        ReceiptView status(@Valid @RequestBody StatusRequest request) {
            return receipt(service.status(request.reference(), request.secret()));
        }

        private static ReceiptView receipt(Receipt r) {
            return new ReceiptView(r.reference(), r.status(), r.expiresAt(), r.facilityName());
        }
    }

    /** Facility staff: the QR code and the queue of submissions waiting at reception. */
    @RestController
    @Tag(name = "Guest self-registration (reception)")
    @PreAuthorize("hasAnyRole('HOTEL_MANAGER', 'HOTEL_RECEPTIONIST')")
    static class Reception {

        private static final SortPolicy SORT = new SortPolicy(Map.of("submittedAt", "submittedAt"),
                Sort.by(Sort.Direction.ASC, "submittedAt"));

        private final SelfRegistrationService service;

        Reception(SelfRegistrationService service) {
            this.service = service;
        }

        @GetMapping("/api/v1/facilities/{facilityId}/registration-link")
        @Operation(summary = "The facility's active QR registration link (204 when there is none)")
        ResponseEntity<RegistrationLinkView> link(@PathVariable UUID facilityId) {
            return service.currentLink(facilityId)
                    .map(l -> ResponseEntity.ok(new RegistrationLinkView(l.link().getId(), l.token(),
                            l.link().getCreatedAt())))
                    .orElseGet(() -> ResponseEntity.noContent().build());
        }

        @GetMapping("/api/v1/facilities/{facilityId}/registration-link/history")
        List<LinkHistoryView> history(@PathVariable UUID facilityId) {
            return service.linkHistory(facilityId).stream().map(l -> new LinkHistoryView(l.getId(),
                    l.getStatus().name(), l.getCreatedAt(), l.getRevokedAt(), l.getRevokeReason())).toList();
        }

        @PostMapping("/api/v1/facilities/{facilityId}/registration-link")
        @ResponseStatus(HttpStatus.CREATED)
        @Operation(summary = "Generate the QR link (facility manager); replaces and revokes the current one")
        RegistrationLinkView generate(@PathVariable UUID facilityId) {
            var l = service.generateLink(facilityId);
            return new RegistrationLinkView(l.link().getId(), l.token(), l.link().getCreatedAt());
        }

        @PostMapping("/api/v1/facilities/{facilityId}/registration-link/revoke")
        @ResponseStatus(HttpStatus.NO_CONTENT)
        @Operation(summary = "Revoke the QR link (facility manager); printed codes stop working")
        void revoke(@PathVariable UUID facilityId, @Valid @RequestBody RevokeLinkRequest request) {
            service.revokeLink(facilityId, request.reason());
        }

        @GetMapping("/api/v1/facilities/{facilityId}/self-registrations")
        PageResponse<QueueItemView> queue(@PathVariable UUID facilityId,
                                          @RequestParam(defaultValue = "PENDING") SelfRegistration.Status status,
                                          @ParameterObject Pageable pageable) {
            return PageResponse.of(service.queue(facilityId, status, SORT.apply(pageable)), Reception::view);
        }

        @GetMapping("/api/v1/facilities/{facilityId}/self-registrations/pending-count")
        PendingCountView pending(@PathVariable UUID facilityId) {
            return new PendingCountView(service.pendingCount(facilityId));
        }

        @GetMapping("/api/v1/facilities/{facilityId}/self-registrations/{id}")
        QueueItemView get(@PathVariable UUID facilityId, @PathVariable UUID id) {
            return view(service.get(facilityId, id));
        }

        @PostMapping("/api/v1/facilities/{facilityId}/self-registrations/{id}/accept")
        @Operation(summary = "Accept after checking the physical document: registers (or links) the guest and verifies")
        AcceptedView accept(@PathVariable UUID facilityId, @PathVariable UUID id,
                            @Valid @RequestBody AcceptRequest request) {
            Registration r = service.accept(facilityId, id, request.version(), request.details().toSubmission());
            return new AcceptedView(r.guest().getId(), r.created(),
                    r.verification() == null ? null : r.verification().outcome().name());
        }

        @PostMapping("/api/v1/facilities/{facilityId}/self-registrations/{id}/reject")
        QueueItemView reject(@PathVariable UUID facilityId, @PathVariable UUID id,
                             @Valid @RequestBody RejectRequest request) {
            SelfRegistration r = service.reject(facilityId, id, request.version(), request.reason());
            return view(new QueueItem(r, null));
        }

        private static QueueItemView view(QueueItem item) {
            SelfRegistration r = item.registration();
            Submission s = item.submission();
            return new QueueItemView(r.getId(), r.getVersion(), r.getReference(), r.getStatus(), r.getDocumentType(),
                    r.getSubmittedAt(), r.getExpiresAt(), r.getDecidedAt(), r.getDecisionReason(), r.getGuestId(),
                    s == null ? null : new SubmissionView(s.documentType(), s.issuingCountry(), s.documentNumber(),
                            s.givenNames(), s.surname(), s.dateOfBirth(), s.sex(), s.nationality(), s.phone(),
                            s.email()));
        }
    }
}
