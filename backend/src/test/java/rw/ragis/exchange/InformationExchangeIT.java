package rw.ragis.exchange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static rw.ragis.Fixtures.json;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

/** Purpose-bound, reviewed, expiring and logged access by RNP and RRA to stay data. */
class InformationExchangeIT extends IntegrationTestBase {

    private static final ZoneId KIGALI = ZoneId.of("Africa/Kigali");
    private static final String PURPOSE = "Follow-up of a reported incident involving a hotel guest (synthetic test).";

    @Autowired
    JdbcClient jdbc;

    private String facility;
    private String documentNumber;
    private LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        facility = fixtures.activeFacility(TestUsers.managerA(), 3); // Gasabo, Kigali City
        String category = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", facility),
                TestUsers.managerA(), "{\"name\":\"Standard\",\"maxOccupancy\":2}")).andReturn().getResponse()
                .getContentAsString(), "$.id");
        String room = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(),
                "{\"categoryId\":\"%s\",\"roomNumber\":\"201\"}".formatted(category))).andReturn().getResponse()
                .getContentAsString(), "$.id");
        documentNumber = "EX" + Fixtures.digits(10);
        String guest = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/guests", facility), TestUsers.managerA(), """
                {"identity":{"documentType":"REFUGEE_ID","issuingCountry":"RWA","documentNumber":"%s","givenNames":"Synthetic",
                 "surname":"EXCHANGESUBJECT","dateOfBirth":"1988-02-02","sex":"MALE","nationality":"COD"}}""".formatted(documentNumber)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.guest.id");
        today = LocalDate.now(KIGALI);
        mvc.perform(json(post("/api/v1/facilities/{f}/stays", facility), TestUsers.managerA(), """
                {"guestId":"%s","roomId":"%s","expectedCheckOutDate":"%s","purpose":"TOURISM","checkedInAt":"%s"}"""
                .formatted(guest, room, today.plusDays(2), Instant.now().minusSeconds(3600)))).andExpect(status().isCreated());
    }

    @Test
    void guestHistoryNeedsApprovalByAnotherSupervisorWithJurisdictionAndEveryAccessIsLogged() throws Exception {
        String body = guestRequest(TestUsers.rnpGasaboOfficer()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.subjectDocumentMasked").value("••••" + documentNumber.substring(documentNumber.length() - 4)))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(documentNumber);
        String id = JsonPath.read(body, "$.id");

        // Not before approval, not by the requester, not by a supervisor without jurisdiction.
        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("exchange.not-available"));
        decide(TestUsers.rnpGasaboOfficer(), id, 0, true, null).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/information-requests/review-queue").with(TestUsers.rnpNorthernSupervisor()))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id), hasSize(0)));
        decide(TestUsers.rnpNorthernSupervisor(), id, 0, true, null).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/information-requests/{id}", id).with(TestUsers.rraAnalyst())).andExpect(status().isNotFound());

        // The Kigali supervisor reviews: a rejection would need a reason; approval opens access.
        mvc.perform(get("/api/v1/information-requests/review-queue").with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id), hasSize(1)));
        decide(TestUsers.rnpKigaliSupervisor(), id, 0, false, "").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("note"));
        decide(TestUsers.rnpKigaliSupervisor(), id, 0, true, "Legal basis checked").andExpect(status().isOk())
                .andExpect(jsonPath("$.request.status").value("APPROVED"))
                .andExpect(jsonPath("$.request.validUntil").isString())
                .andExpect(jsonPath("$.decisions[0].decision").value("APPROVED"));

        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guest.displayName").value("EXCHANGESUBJECT, Synthetic"))
                .andExpect(jsonPath("$.stays", hasSize(1)))
                .andExpect(jsonPath("$.stays[0].facility.id").value(facility))
                .andExpect(jsonPath("$.stays[0].roomNumbers[0]").value("201"));
        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rnpGasaboOfficer())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/information-requests/{id}", id).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(jsonPath("$.accessLog", hasSize(2)))
                .andExpect(jsonPath("$.accessLog[0].recordsReturned").value(1))
                .andExpect(jsonPath("$.canAccessData").value(true));

        // Auditors see the request and its log, never the data.
        mvc.perform(get("/api/v1/information-requests/{id}", id).with(TestUsers.securityAuditor()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canAccessData").value(false));
        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.securityAuditor()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/information-requests").with(TestUsers.securityAuditor())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/information-requests").with(TestUsers.rnpKigaliSupervisor())).andExpect(status().isForbidden());

        // Once expired, nothing more is delivered.
        jdbc.sql("UPDATE institutional.information_requests SET valid_until = now() - interval '1 minute' WHERE id = :id::uuid")
                .param("id", id).update();
        mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/information-requests/{id}", id).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(jsonPath("$.request.status").value("EXPIRED"));

        assertThatThrownBy(() -> jdbc.sql("UPDATE institutional.information_access_log SET records_returned = 0").update())
                .rootCause().hasMessageMatching("(?s).*(permission denied|append-only).*");
    }

    @Test
    void rraReceivesFacilityStayRecordsWithoutGuestIdentityAfterRnpApproval() throws Exception {
        String id = JsonPath.read(facilityRequest(TestUsers.rraAnalyst()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/v1/information-requests/review-queue").with(TestUsers.rnpNorthernSupervisor()))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id), hasSize(0)));
        decide(TestUsers.rnpKigaliSupervisor(), id, 0, true, null).andExpect(status().isOk());
        String data = mvc.perform(get("/api/v1/information-requests/{id}/data", id).with(TestUsers.rraAnalyst()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guest").doesNotExist())
                .andExpect(jsonPath("$.stays", hasSize(1)))
                .andExpect(jsonPath("$.stays[0].guestNationality").value("COD"))
                .andReturn().getResponse().getContentAsString();
        assertThat(data).doesNotContain("EXCHANGESUBJECT").doesNotContain(documentNumber);
    }

    @Test
    void requestsFollowTheConfiguredWorkflow() throws Exception {
        // RRA may not ask for a person's stay history; hotels and administrators have no access at all.
        guestRequest(TestUsers.rraAnalyst()).andExpect(status().isForbidden());
        for (RequestPostProcessor user : List.of(TestUsers.managerA(), TestUsers.platformAdmin())) {
            guestRequest(user).andExpect(status().isForbidden());
        }
        // Purpose and period rules.
        mvc.perform(json(post("/api/v1/information-requests"), TestUsers.rnpGasaboOfficer(), """
                {"category":"GUEST_STAY_HISTORY","purpose":"too short","legalBasis":"Case 1","periodFrom":"%s","periodTo":"%s",
                 "documentType":"REFUGEE_ID","issuingCountry":"RWA","documentNumber":"%s"}"""
                .formatted(today.minusDays(3), today, documentNumber))).andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/v1/information-requests"), TestUsers.rraAnalyst(), """
                {"category":"FACILITY_STAY_RECORDS","purpose":"%s","legalBasis":"Case 1","periodFrom":"%s","periodTo":"%s",
                 "facilityId":"%s"}""".formatted(PURPOSE, today.minusDays(200), today, facility)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors[0].field").value("periodTo"));

        // The requester can withdraw while waiting; afterwards no decision is possible.
        String id = JsonPath.read(guestRequest(TestUsers.rnpGasaboOfficer()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(json(post("/api/v1/information-requests/{id}/withdraw", id), TestUsers.rnpGasaboOfficer(), "{\"version\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.request.status").value("WITHDRAWN"));
        decide(TestUsers.rnpKigaliSupervisor(), id, 1, true, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("exchange.not-pending"));
        mvc.perform(get("/api/v1/information-requests/mine").with(TestUsers.rnpGasaboOfficer()))
                .andExpect(jsonPath("$.items[?(@.id == '%s')].status".formatted(id)).value("WITHDRAWN"));
    }

    private ResultActions guestRequest(RequestPostProcessor user) throws Exception {
        return mvc.perform(json(post("/api/v1/information-requests"), user, """
                {"category":"GUEST_STAY_HISTORY","purpose":"%s","legalBasis":"Case RNP-TEST-001","periodFrom":"%s",
                 "periodTo":"%s","documentType":"REFUGEE_ID","issuingCountry":"RWA","documentNumber":"%s"}"""
                .formatted(PURPOSE, today.minusDays(7), today, documentNumber)));
    }

    private ResultActions facilityRequest(RequestPostProcessor user) throws Exception {
        return mvc.perform(json(post("/api/v1/information-requests"), user, """
                {"category":"FACILITY_STAY_RECORDS","purpose":"%s","legalBasis":"Tax audit TA-TEST-01","periodFrom":"%s",
                 "periodTo":"%s","facilityId":"%s"}""".formatted(PURPOSE, today.minusDays(7), today, facility)));
    }

    private ResultActions decide(RequestPostProcessor user, String id, int version, boolean approve, String note) throws Exception {
        return mvc.perform(json(post("/api/v1/information-requests/{id}/decision", id), user,
                "{\"version\":%d,\"approve\":%s%s}".formatted(version, approve,
                        note == null ? "" : ",\"note\":\"" + note + "\"")));
    }
}
