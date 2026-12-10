package rw.ragis.guest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static rw.ragis.Fixtures.json;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;
import rw.ragis.guest.internal.app.SelfRegistrationService;

/** QR self-registration end to end: QR management, the anonymous guest flow and the reception queue. */
class SelfRegistrationIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;
    @Autowired
    SelfRegistrationService service;

    private Fixtures fixtures;
    private String facility;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        fixtures = new Fixtures(mvc);
        facility = fixtures.activeFacility(TestUsers.managerA(), 5);
        fixtures.assignReceptionist(facility, TestUsers.managerA());
        token = JsonPath.read(mvc.perform(post("/api/v1/facilities/{f}/registration-link", facility).with(TestUsers.managerA()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.token");
    }

    @Test
    void guestRegistersOnTheirPhoneAndReceptionAcceptsAfterCheckingTheDocument() throws Exception {
        String session = open(token).andExpect(status().isCreated())
                .andExpect(jsonPath("$.facility.name").isString())
                .andExpect(jsonPath("$.consentVersion").value("2026-12-v1"))
                .andReturn().getResponse().getContentAsString();
        String sessionId = JsonPath.read(session, "$.sessionId");
        String secret = JsonPath.read(session, "$.secret");
        assertThat(session).doesNotContain(facility); // the facility's internal id is not disclosed

        String number = "SR" + Fixtures.digits(8);
        submit(sessionId, "wrong-secret", "2026-12-v1", number).andExpect(status().isNotFound());
        submit(sessionId, secret, "old-notice", number).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("consent"));
        String receipt = submit(sessionId, secret, "2026-12-v1", number).andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference", startsWith("RG-")))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String reference = JsonPath.read(receipt, "$.reference");
        submit(sessionId, secret, "2026-12-v1", number).andExpect(status().isConflict());

        // Status needs the device's secret and returns no personal data.
        String status = publicPost("/api/v1/public/registration/status",
                "{\"reference\":\"%s\",\"secret\":\"%s\"}".formatted(reference, secret))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        assertThat(status).doesNotContain("SELFREG").doesNotContain(number);
        publicPost("/api/v1/public/registration/status", "{\"reference\":\"%s\",\"secret\":\"guess\"}".formatted(reference))
                .andExpect(status().isNotFound());

        // Stored encrypted: the document number is not in the row in clear.
        String payload = jdbc.sql("SELECT payload_enc FROM identity.self_registrations WHERE reference = :r")
                .param("r", reference).query(String.class).single();
        assertThat(payload).doesNotContain(number).doesNotContain("SELFREG");

        // Reception sees the queue with the submitted details, then accepts (with a corrected name).
        String queue = mvc.perform(get("/api/v1/facilities/{f}/self-registrations", facility).with(TestUsers.receptionist()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].details.documentNumber").value(number))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(queue, "$.items[0].id");
        int version = JsonPath.read(queue, "$.items[0].version");
        String accepted = mvc.perform(json(post("/api/v1/facilities/{f}/self-registrations/{id}/accept", facility, id),
                        TestUsers.receptionist(), "{\"version\":%d,\"details\":%s}".formatted(version,
                                details(number, "SELFREGISTERED"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.guestCreated").value(true))
                .andReturn().getResponse().getContentAsString();
        String guestId = JsonPath.read(accepted, "$.guestId");
        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facility, guestId).with(TestUsers.receptionist()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.surname").value("SELFREGISTERED"));

        // Closed: personal data gone from the submission, outcome kept.
        assertThat(jdbc.sql("SELECT payload_enc FROM identity.self_registrations WHERE reference = :r")
                .param("r", reference).query(String.class).optional()).isEmpty();
        publicPost("/api/v1/public/registration/status", "{\"reference\":\"%s\",\"secret\":\"%s\"}".formatted(reference, secret))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mvc.perform(json(post("/api/v1/facilities/{f}/self-registrations/{id}/accept", facility, id),
                        TestUsers.receptionist(), "{\"version\":%d,\"details\":%s}".formatted(version + 1, details(number, "X"))))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void receptionRejectsAndOverdueSubmissionsExpireWithTheirDataCleared() throws Exception {
        String rejectId = submitted("SR" + Fixtures.digits(8));
        int v = version(rejectId);
        mvc.perform(json(post("/api/v1/facilities/{f}/self-registrations/{id}/reject", facility, rejectId),
                        TestUsers.receptionist(), "{\"version\":%d,\"reason\":\"Guest did not arrive\"}".formatted(v)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.details").doesNotExist());

        String expireId = submitted("SR" + Fixtures.digits(8));
        jdbc.sql("UPDATE identity.self_registrations SET expires_at = now() - interval '1 minute' WHERE id = :id::uuid")
                .param("id", expireId).update();
        service.expireOverdue();
        String row = jdbc.sql("SELECT status || ':' || coalesce(payload_enc, 'cleared') FROM identity.self_registrations WHERE id = :id::uuid")
                .param("id", expireId).query(String.class).single();
        assertThat(row).isEqualTo("EXPIRED:cleared");
        mvc.perform(get("/api/v1/facilities/{f}/self-registrations", facility).param("status", "EXPIRED")
                .with(TestUsers.receptionist())).andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void qrCodesAreSignedRevocableAndOnlyWorkForActiveFacilities() throws Exception {
        // Tampered or invented tokens identify nothing.
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "BB" : "AA");
        open(tampered).andExpect(status().isNotFound());
        open("not-a-token").andExpect(status().isNotFound());

        // Only the manager changes the QR; regenerating revokes the old code.
        mvc.perform(post("/api/v1/facilities/{f}/registration-link", facility).with(TestUsers.receptionist()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/facilities/{f}/registration-link", facility).with(TestUsers.receptionist()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").value(token));
        String renewed = JsonPath.read(mvc.perform(post("/api/v1/facilities/{f}/registration-link", facility)
                .with(TestUsers.managerA())).andReturn().getResponse().getContentAsString(), "$.token");
        open(token).andExpect(status().isNotFound());
        open(renewed).andExpect(status().isCreated());
        mvc.perform(json(post("/api/v1/facilities/{f}/registration-link/revoke", facility), TestUsers.managerA(),
                "{\"reason\":\"QR poster stolen\"}")).andExpect(status().isNoContent());
        open(renewed).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities/{f}/registration-link", facility).with(TestUsers.managerA()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/facilities/{f}/registration-link/history", facility).with(TestUsers.managerA()))
                .andExpect(jsonPath("$", hasSize(2))).andExpect(jsonPath("$[0].revokeReason").value("QR poster stolen"));

        // A pending facility can print its QR, but guests cannot register through it yet.
        String pending = fixtures.pendingFacility(TestUsers.managerA(), 5);
        String pendingToken = JsonPath.read(mvc.perform(post("/api/v1/facilities/{f}/registration-link", pending)
                .with(TestUsers.managerA())).andReturn().getResponse().getContentAsString(), "$.token");
        open(pendingToken).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("self-registration.closed"));
    }

    @Test
    void theQueueIsVisibleOnlyToTheFacilitysStaff() throws Exception {
        submitted("SR" + Fixtures.digits(8));
        mvc.perform(get("/api/v1/facilities/{f}/self-registrations", facility).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities/{f}/self-registrations", facility).with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/facilities/{f}/self-registrations", facility)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/facilities/{f}/registration-link", facility)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/facilities/{f}/self-registrations/pending-count", facility).with(TestUsers.receptionist()))
                .andExpect(jsonPath("$.pending").value(1));
    }

    // ---- Helpers ----------------------------------------------------------------------------------

    private ResultActions open(String qrToken) throws Exception {
        return publicPost("/api/v1/public/registration/sessions", "{\"token\":\"%s\"}".formatted(qrToken));
    }

    private ResultActions submit(String sessionId, String secret, String consent, String number) throws Exception {
        return publicPost("/api/v1/public/registration/sessions/" + sessionId + "/submission",
                "{\"secret\":\"%s\",\"consentVersion\":\"%s\",\"details\":%s}".formatted(secret, consent,
                        details(number, "SELFREG")));
    }

    private ResultActions publicPost(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String details(String number, String surname) {
        return """
                {"documentType":"REFUGEE_ID","issuingCountry":"RWA","documentNumber":"%s","givenNames":"Synthetic",
                 "surname":"%s","dateOfBirth":"1991-05-17","sex":"FEMALE","nationality":"COD","phone":"+250 700 000 111"}"""
                .formatted(number, surname);
    }

    private String submitted(String number) throws Exception {
        String session = open(token).andReturn().getResponse().getContentAsString();
        String sessionId = JsonPath.read(session, "$.sessionId");
        String secret = JsonPath.read(session, "$.secret");
        String reference = JsonPath.read(submit(sessionId, secret, "2026-12-v1", number).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.reference");
        return jdbc.sql("SELECT id::text FROM identity.self_registrations WHERE reference = :r").param("r", reference)
                .query(String.class).single();
    }

    private int version(String id) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/facilities/{f}/self-registrations/{id}", facility, id)
                .with(TestUsers.receptionist())).andReturn().getResponse().getContentAsString(), "$.version");
    }
}
