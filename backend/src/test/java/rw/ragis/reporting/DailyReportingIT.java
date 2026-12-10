package rw.ragis.reporting;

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
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

/** Daily reports computed from stays, submitted once, amended with history, and seen by RNP in scope. */
class DailyReportingIT extends IntegrationTestBase {

    private static final ZoneId KIGALI = ZoneId.of("Africa/Kigali");

    @Autowired
    JdbcClient jdbc;

    private String facility;
    private LocalDate yesterday;
    private String dayUseStay;
    private int dayUseVersion;

    @BeforeEach
    void setUp() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        facility = fixtures.activeFacility(TestUsers.managerA(), 5);
        fixtures.assignReceptionist(facility, TestUsers.managerA());
        String category = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", facility),
                TestUsers.managerA(), "{\"name\":\"Standard\",\"maxOccupancy\":2}")).andReturn().getResponse()
                .getContentAsString(), "$.id");
        String room101 = room(category, "101");
        String room102 = room(category, "102");
        String overnightGuest = fixtures.guest(facility, TestUsers.receptionist());
        String dayGuest = fixtures.guest(facility, TestUsers.receptionist());

        yesterday = LocalDate.now(KIGALI).minusDays(1);
        checkIn(overnightGuest, room101, at(yesterday, 10)).andExpect(status().isCreated());
        String body = checkIn(dayGuest, room102, at(yesterday, 11)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        dayUseStay = JsonPath.read(body, "$.stay.id");
        int v = JsonPath.read(body, "$.stay.version");
        body = mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/check-out", facility, dayUseStay), TestUsers.receptionist(),
                "{\"version\":%d,\"checkedOutAt\":\"%s\"}".formatted(v, at(yesterday, 15))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        dayUseVersion = JsonPath.read(body, "$.stay.version");
    }

    @Test
    void figuresAreComputedFromStaysReviewedAndSubmittedOnce() throws Exception {
        String preview = mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday)
                        .with(TestUsers.receptionist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.current.checkIns").value(2))
                .andExpect(jsonPath("$.current.checkOuts").value(1))
                .andExpect(jsonPath("$.current.activeStays").value(1))
                .andExpect(jsonPath("$.current.occupiedRooms").value(1))
                .andExpect(jsonPath("$.current.availableRooms").value(1))
                .andExpect(jsonPath("$.current.roomNights").value(2)) // one overnight room + one day-use room
                .andExpect(jsonPath("$.current.cancelledStays").value(0))
                .andExpect(jsonPath("$.current.outstandingVerifications").value(1))
                .andExpect(jsonPath("$.report").doesNotExist())
                .andExpect(jsonPath("$.blockedReason").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String reviewed = figuresOf(preview, "$.current");

        submit(TestUsers.receptionist(), yesterday, reviewed.replace("\"checkIns\":2", "\"checkIns\":5"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("report.figures-changed"));
        submit(TestUsers.receptionist(), yesterday, reviewed).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.currentRevision").value(1))
                .andExpect(jsonPath("$.figures.roomNights").value(2));
        submit(TestUsers.managerA(), yesterday, reviewed).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("report.already-submitted"));

        // Today is not over yet.
        LocalDate today = LocalDate.now(KIGALI);
        mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, today).with(TestUsers.receptionist()))
                .andExpect(jsonPath("$.blockedReason").value("A day can be reported once it is over."));
        submit(TestUsers.receptionist(), today, reviewed).andExpect(status().isUnprocessableContent());

        mvc.perform(get("/api/v1/facilities/{f}/daily-reports", facility).param("from", yesterday.minusDays(2).toString())
                        .param("to", today.toString()).with(TestUsers.receptionist()))
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[1].status").value(org.hamcrest.Matchers.oneOf("SUBMITTED", "LATE")));
    }

    @Test
    void laterChangesAreSubmittedAsAmendmentsByTheManagerAndEveryRevisionIsKept() throws Exception {
        String first = figuresOf(mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday)
                .with(TestUsers.receptionist())).andReturn().getResponse().getContentAsString(), "$.current");
        submit(TestUsers.receptionist(), yesterday, first).andExpect(status().isCreated());

        // The day-use stay turns out to have been recorded in error.
        mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/void", facility, dayUseStay), TestUsers.managerA(),
                "{\"version\":%d,\"reason\":\"Recorded for the wrong facility\"}".formatted(dayUseVersion)))
                .andExpect(status().isOk());
        String preview = mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday)
                        .with(TestUsers.receptionist()))
                .andExpect(jsonPath("$.differs").value(true))
                .andExpect(jsonPath("$.current.checkIns").value(1))
                .andExpect(jsonPath("$.current.roomNights").value(1))
                .andReturn().getResponse().getContentAsString();
        String current = figuresOf(preview, "$.current");
        String amend = "{\"expectedRevision\":%d,\"reviewed\":%s,\"reason\":\"%s\"}";

        mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}/amendments", facility, yesterday),
                TestUsers.receptionist(), amend.formatted(1, current, "Voided stay"))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}/amendments", facility, yesterday),
                TestUsers.managerA(), amend.formatted(2, current, "Voided stay"))).andExpect(status().isConflict());
        mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}/amendments", facility, yesterday),
                        TestUsers.managerA(), amend.formatted(1, current, "Voided stay recorded in error")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AMENDED"))
                .andExpect(jsonPath("$.currentRevision").value(2))
                .andExpect(jsonPath("$.revisions", hasSize(2)))
                .andExpect(jsonPath("$.revisions[0].figures.checkIns").value(2))
                .andExpect(jsonPath("$.revisions[1].figures.checkIns").value(1))
                .andExpect(jsonPath("$.revisions[1].note").value("Voided stay recorded in error"));
        mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}/amendments", facility, yesterday),
                        TestUsers.managerA(), amend.formatted(2, current, "Nothing changed")))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("report.unchanged"));

        assertThatThrownBy(() -> jdbc.sql("UPDATE reporting.daily_report_revisions SET check_ins = 9").update())
                .rootCause().hasMessageMatching("(?s).*(permission denied|append-only).*");
    }

    @Test
    void rnpSeesComplianceAndFiguresOnlyWithinItsJurisdiction() throws Exception {
        String reviewed = figuresOf(mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday)
                .with(TestUsers.receptionist())).andReturn().getResponse().getContentAsString(), "$.current");
        submit(TestUsers.receptionist(), yesterday, reviewed).andExpect(status().isCreated());
        String from = yesterday.minusDays(6).toString();
        String to = yesterday.toString();

        String body = mvc.perform(get("/api/v1/reporting/compliance").param("from", from).param("to", to)
                        .with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> mine = JsonPath.read(body, "$[?(@.facility.id == '%s')]".formatted(facility));
        assertThat(mine).hasSize(1);
        List<String> latest = JsonPath.read(body, "$[?(@.facility.id == '%s')].days[0].status".formatted(facility));
        assertThat(latest).singleElement().isIn("SUBMITTED", "LATE");
        assertThat(body).doesNotContain("FIXTURE").doesNotContain("GUEST");

        mvc.perform(get("/api/v1/reporting/facilities/{f}/reports", facility).param("from", from).param("to", to)
                        .with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].figures.roomNights").value(2));

        String northern = mvc.perform(get("/api/v1/reporting/compliance").param("from", from).param("to", to)
                .with(TestUsers.rnpNorthernSupervisor())).andReturn().getResponse().getContentAsString();
        assertThat(northern).doesNotContain(facility);
        mvc.perform(get("/api/v1/reporting/facilities/{f}/reports", facility).param("from", from).param("to", to)
                .with(TestUsers.rnpNorthernSupervisor())).andExpect(status().isNotFound());
        for (var user : List.of(TestUsers.managerA(), TestUsers.rraAnalyst(), TestUsers.platformAdmin())) {
            mvc.perform(get("/api/v1/reporting/compliance").param("from", from).param("to", to).with(user))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/reporting/compliance").param("from", "2026-01-01").param("to", "2026-12-31")
                .with(TestUsers.rnpKigaliSupervisor())).andExpect(status().isUnprocessableContent());
    }

    // ---- Helpers ----------------------------------------------------------------------------------

    private static Instant at(LocalDate day, int hour) {
        return day.atTime(hour, 0).atZone(KIGALI).toInstant();
    }

    private String room(String category, String number) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(),
                "{\"categoryId\":\"%s\",\"roomNumber\":\"%s\"}".formatted(category, number)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions checkIn(String guest, String room, Instant at) throws Exception {
        return mvc.perform(json(post("/api/v1/facilities/{f}/stays", facility), TestUsers.receptionist(), """
                {"guestId":"%s","roomId":"%s","expectedCheckOutDate":"%s","purpose":"BUSINESS","checkedInAt":"%s"}"""
                .formatted(guest, room, LocalDate.now(KIGALI).plusDays(2), at)));
    }

    private ResultActions submit(org.springframework.test.web.servlet.request.RequestPostProcessor user, LocalDate date,
                                 String reviewed) throws Exception {
        return mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}", facility, date), user,
                "{\"reviewed\":%s}".formatted(reviewed)));
    }

    private static String figuresOf(String json, String path) {
        Map<String, Object> figures = JsonPath.read(json, path);
        StringBuilder sb = new StringBuilder("{");
        figures.forEach((k, v) -> sb.append(sb.length() > 1 ? "," : "").append('"').append(k).append("\":").append(v));
        return sb.append('}').toString();
    }
}
