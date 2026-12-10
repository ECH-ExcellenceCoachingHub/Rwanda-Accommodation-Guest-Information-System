package rw.ragis.taxintel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static rw.ragis.Fixtures.json;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

/** Side-by-side figures with their sources, and the two-person human review. */
class TaxIntelligenceIT extends IntegrationTestBase {

    private static final ZoneId KIGALI = ZoneId.of("Africa/Kigali");
    private static final RequestPostProcessor RRA_SUPERVISOR = TestUsers.user("33333333-0000-4000-8000-000000000002",
            "rra.supervisor", "RRA", null, null, "RRA_SUPERVISOR");
    private static final RequestPostProcessor OTHER_RRA_SUPERVISOR = TestUsers.user("33333333-0000-4000-8000-000000000003",
            "rra.supervisor2", "RRA", null, null, "RRA_SUPERVISOR");

    @Autowired
    JdbcClient jdbc;

    private String businessId;
    private String month;

    @BeforeEach
    void setUp() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        String facility = fixtures.activeFacility(TestUsers.managerA(), 3);
        businessId = jdbc.sql("SELECT business_id::text FROM accommodation.accommodation_facilities WHERE id = :id::uuid")
                .param("id", facility).query(String.class).single();
        String category = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", facility),
                TestUsers.managerA(), "{\"name\":\"Standard\",\"maxOccupancy\":2}")).andReturn().getResponse()
                .getContentAsString(), "$.id");
        String room = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(),
                "{\"categoryId\":\"%s\",\"roomNumber\":\"301\"}".formatted(category))).andReturn().getResponse()
                .getContentAsString(), "$.id");
        String guest = fixtures.guest(facility, TestUsers.managerA());
        LocalDate yesterday = LocalDate.now(KIGALI).minusDays(1);
        month = YearMonth.from(yesterday).toString();
        mvc.perform(json(post("/api/v1/facilities/{f}/stays", facility), TestUsers.managerA(), """
                {"guestId":"%s","roomId":"%s","expectedCheckOutDate":"%s","purpose":"BUSINESS","checkedInAt":"%s"}"""
                .formatted(guest, room, yesterday.plusDays(3), yesterday.atTime(10, 0).atZone(KIGALI).toInstant())))
                .andExpect(status().isCreated());
        String preview = mvc.perform(get("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday)
                .with(TestUsers.managerA())).andReturn().getResponse().getContentAsString();
        Map<String, Object> figures = JsonPath.read(preview, "$.current");
        StringBuilder reviewed = new StringBuilder("{");
        figures.forEach((k, v) -> reviewed.append(reviewed.length() > 1 ? "," : "").append('"').append(k).append("\":").append(v));
        mvc.perform(json(post("/api/v1/facilities/{f}/daily-reports/{d}", facility, yesterday), TestUsers.managerA(),
                "{\"reviewed\":" + reviewed + "}}")).andExpect(status().isCreated());
    }

    @Test
    void figuresKeepTheirSourcesApartAndDeclarationsAreLabelledIllustrative() throws Exception {
        String body = overview(TestUsers.rraAnalyst()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String row = "$[?(@.businessId == '%s')]".formatted(businessId);
        assertThat(JsonPath.<List<Integer>>read(body, row + ".derivedRoomNights")).containsExactly(1);
        assertThat(JsonPath.<List<Integer>>read(body, row + ".reportedRoomNights")).containsExactly(1);
        assertThat(JsonPath.<List<Integer>>read(body, row + ".reportedMinusDerived")).containsExactly(0);
        assertThat(JsonPath.<List<String>>read(body, row + ".declaration.source")).containsExactly("MOCK_RRA_DECLARATIONS_ILLUSTRATIVE");
        assertThat(JsonPath.<List<Boolean>>read(body, row + ".declaration.illustrative")).containsExactly(true);
        assertThat(JsonPath.<List<String>>read(body, row + ".indicators[*].code")).containsExactly("NO_DECLARATION");
        assertThat(JsonPath.<List<Boolean>>read(body, row + ".reviewSuggested")).containsExactly(false);
        assertThat(body).doesNotContain("FIXTURE").doesNotContain("GUEST"); // no guest data at all

        for (RequestPostProcessor user : List.of(TestUsers.managerA(), TestUsers.rnpKigaliSupervisor(), TestUsers.platformAdmin())) {
            overview(user).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/tax-intelligence/overview").param("month", "2026-13").with(TestUsers.rraAnalyst()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/tax-intelligence/businesses/{b}/trend", businessId).param("months", "3")
                .with(TestUsers.rraAnalyst())).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void onlyASupervisorOtherThanTheProposerConfirmsAFinding() throws Exception {
        String review = mvc.perform(json(post("/api/v1/tax-intelligence/reviews"), TestUsers.rraAnalyst(),
                        "{\"businessId\":\"%s\",\"period\":\"%s\"}".formatted(businessId, month)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.derivedRoomNights").value(1))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(review, "$.id");
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews"), TestUsers.rraAnalyst(),
                "{\"businessId\":\"%s\",\"period\":\"%s\"}".formatted(businessId, month))).andExpect(status().isConflict());

        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/notes", id), TestUsers.rraAnalyst(),
                "{\"body\":\"Compared with the facility's own records.\"}")).andExpect(status().isOk());
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/proposal", id), TestUsers.rraAnalyst(),
                        "{\"version\":0,\"outcome\":\"NO_ISSUE\",\"text\":\"Figures are consistent.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.review.status").value("PROPOSED"));
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/decision", id), TestUsers.rraAnalyst(),
                "{\"version\":1,\"outcome\":\"NO_ISSUE\",\"text\":\"Confirmed\"}")).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/decision", id), RRA_SUPERVISOR,
                        "{\"version\":1,\"outcome\":\"NO_ISSUE\",\"text\":\"Confirmed after checking.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review.status").value("CLOSED"))
                .andExpect(jsonPath("$.review.outcome").value("NO_ISSUE"))
                .andExpect(jsonPath("$.notes.length()").value(3));

        // A new review is possible once closed; a supervisor cannot confirm their own proposal.
        String second = JsonPath.read(mvc.perform(json(post("/api/v1/tax-intelligence/reviews"), RRA_SUPERVISOR,
                "{\"businessId\":\"%s\",\"period\":\"%s\"}".formatted(businessId, month))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/proposal", second), RRA_SUPERVISOR,
                "{\"version\":0,\"outcome\":\"REFERRED\",\"text\":\"Refer for an audit.\"}")).andExpect(status().isOk());
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/decision", second), RRA_SUPERVISOR,
                        "{\"version\":1,\"outcome\":\"REFERRED\",\"text\":\"Self-confirmed\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("tax-review.same-person"));
        mvc.perform(json(post("/api/v1/tax-intelligence/reviews/{id}/decision", second), OTHER_RRA_SUPERVISOR,
                "{\"version\":1,\"outcome\":\"EXPLAINED\",\"text\":\"Explained by the facility.\"}")).andExpect(status().isOk());

        assertThatThrownBy(() -> jdbc.sql("UPDATE tax_intel.review_notes SET body = 'changed'").update())
                .rootCause().hasMessageMatching("(?s).*(permission denied|append-only).*");
    }

    private ResultActions overview(RequestPostProcessor user) throws Exception {
        return mvc.perform(get("/api/v1/tax-intelligence/overview").param("month", month).with(user));
    }
}
