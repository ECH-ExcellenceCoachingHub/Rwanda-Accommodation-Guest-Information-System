package rw.ragis.guest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

/**
 * Enumeration protection on guest lookups and identity re-verification (limits lowered in the
 * test profile: guest-lookup 12, identity-verification 5 per user and facility per hour).
 */
class GuestRateLimitIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Test
    void documentLookupsArePerUserAndFacilityAndRefusedWithRetryAfter() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        String facility = fixtures.activeFacility(TestUsers.managerA(), 5);
        fixtures.assignReceptionist(facility, TestUsers.managerA());
        long eventsBefore = rateLimitedEvents();

        for (int i = 0; i < 12; i++) {
            mvc.perform(lookup(facility, TestUsers.receptionist(), "SYNNOPE" + i)).andExpect(status().isNotFound());
        }
        mvc.perform(lookup(facility, TestUsers.receptionist(), "SYNNOPE99"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("request.rate-limited"))
                .andExpect(jsonPath("$.correlationId").isString());
        // Listing counts against the same budget.
        mvc.perform(get("/api/v1/facilities/{f}/guests", facility).with(TestUsers.receptionist()))
                .andExpect(status().isTooManyRequests());

        // Another user at the same facility, and the same user at another facility, are unaffected.
        mvc.perform(lookup(facility, TestUsers.managerA(), "SYNNOPE99")).andExpect(status().isNotFound());
        String other = fixtures.activeFacility(TestUsers.managerA(), 5);
        fixtures.assignReceptionist(other, TestUsers.managerA());
        mvc.perform(lookup(other, TestUsers.receptionist(), "SYNNOPE99")).andExpect(status().isNotFound());

        assertThat(rateLimitedEvents()).isEqualTo(eventsBefore + 2);
        String detail = jdbc.sql("""
                SELECT detail FROM security.security_events WHERE event_type = 'RATE_LIMITED'
                ORDER BY occurred_at DESC LIMIT 1""").query(String.class).single();
        assertThat(detail).isEqualTo("guest-lookup"); // policy only: no user, facility or document
    }

    @Test
    void outOfScopeCallsAreRefusedBeforeTheyCount() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        String facility = fixtures.activeFacility(TestUsers.managerA(), 5);
        for (int i = 0; i < 15; i++) {
            mvc.perform(lookup(facility, TestUsers.managerB(), "SYNNOPE" + i)).andExpect(status().isNotFound());
        }
    }

    @Test
    void repeatedReverificationIsLimited() throws Exception {
        Fixtures fixtures = new Fixtures(mvc);
        String facility = fixtures.activeFacility(TestUsers.managerA(), 5);
        String guest = fixtures.guest(facility, TestUsers.managerA());
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/facilities/{f}/guests/{g}/verification", facility, guest).with(TestUsers.managerA()))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/facilities/{f}/guests/{g}/verification", facility, guest).with(TestUsers.managerA()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("request.rate-limited"));
    }

    private static MockHttpServletRequestBuilder lookup(String facility, RequestPostProcessor user, String number) {
        return get("/api/v1/facilities/{f}/guests/by-document", facility).with(user)
                .param("documentType", "PASSPORT").param("issuingCountry", "KEN").param("documentNumber", number);
    }

    private long rateLimitedEvents() {
        return jdbc.sql("SELECT count(*) FROM security.security_events WHERE event_type = 'RATE_LIMITED'")
                .query(Long.class).single();
    }
}
