package rw.ragis.guest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;
import rw.ragis.shared.Hashing;

/**
 * Guest identity API against a real database (as the least-privilege role) with the synthetic
 * NIDA/DGIE mocks. Covers registration, duplicate handling, protection at rest, verification
 * outcomes, corrections and access scoping.
 */
class GuestIdentityIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    private String facilityA;   // ACTIVE, manager A + receptionist
    private String facilityB;   // ACTIVE, manager B

    @BeforeEach
    void activeFacilities() throws Exception {
        facilityA = activeFacility(TestUsers.managerA());
        facilityB = activeFacility(TestUsers.managerB());
        mvc.perform(json(post("/api/v1/facilities/{id}/staff", facilityA), TestUsers.managerA(), """
                        {"userSubject":"%s","displayName":"Test Receptionist","facilityRole":"RECEPTIONIST"}"""
                        .formatted(TestUsers.RECEPTIONIST)))
                .andExpect(status().isCreated());
    }

    // ---- Registration, protection at rest, duplicates ------------------------------------------------

    @Test
    void registersVerifiedGuestAndProtectsIdentifiersAtRest() throws Exception {
        String response = mvc.perform(register(facilityA, TestUsers.receptionist(), "NATIONAL_ID", "RWA",
                        "9990 0000 0000 0001", "Synthetic Amani", "TESTPERSON", "1990-04-12",
                        "{\"phone\":\"+250 788 123 456\",\"email\":\"guest@example.test\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.outcome").value("CREATED"))
                .andExpect(jsonPath("$.guest.documentNumberMasked").value("••••0001"))
                .andExpect(jsonPath("$.guest.issuingCountryName").value("Rwanda"))
                .andExpect(jsonPath("$.guest.phone").value("+250788123456"))
                .andExpect(jsonPath("$.guest.verification.status").value("VERIFIED"))
                .andExpect(jsonPath("$.guest.verification.source").value("MOCK_NIDA_SYNTHETIC"))
                .andExpect(jsonPath("$.guest.verification.syntheticData").value(true))
                .andExpect(jsonPath("$.attempt.provider").value("NIDA"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("9990000000000001");
        String guestId = JsonPath.read(response, "$.guest.id");

        var row = jdbc.sql("""
                SELECT document_number_enc, document_blind_index, phone_enc, email_enc
                FROM identity.guests WHERE id = :id::uuid""").param("id", guestId).query().singleRow();
        assertThat(row.get("document_number_enc").toString()).startsWith("k1:").doesNotContain("9990000000000001");
        assertThat(row.get("document_blind_index").toString()).matches("^[0-9a-f]{64}$")
                .isNotEqualTo(Hashing.sha256Hex("NATIONAL_ID|RWA|9990000000000001"));
        assertThat(row.get("phone_enc").toString()).doesNotContain("788123456");
        assertThat(row.get("email_enc").toString()).doesNotContain("example.test");

        // Neither the audit trail nor the integration log holds the number or the names.
        Long leakedAudit = jdbc.sql("""
                SELECT count(*) FROM audit.audit_logs WHERE details::text LIKE '%9990000000000001%'
                   OR details::text LIKE '%Amani%' OR details::text LIKE '%TESTPERSON%'""").query(Long.class).single();
        assertThat(leakedAudit).isZero();
        Long leakedLog = jdbc.sql("""
                SELECT count(*) FROM integration.integration_logs
                WHERE subject_ref_hash = :plain""").param("plain", Hashing.sha256Hex("9990000000000001"))
                .query(Long.class).single();
        assertThat(leakedLog).isZero();
    }

    @Test
    void knownDocumentLinksOnlyWhenPersonalDetailsMatch() throws Exception {
        String first = mvc.perform(register(facilityA, TestUsers.managerA(), "PASSPORT", "KEN", "SYNKE0001",
                        "Synthetic Wanjiru", "TESTTRAVELLER", "1992-02-14", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guest.verification.status").value("VERIFIED"))
                .andExpect(jsonPath("$.attempt.provider").value("DGIE"))
                .andReturn().getResponse().getContentAsString();
        String guestId = JsonPath.read(first, "$.guest.id");

        // Facility B, document typed differently, names in other case: same person, same record.
        mvc.perform(register(facilityB, TestUsers.managerB(), "PASSPORT", "KEN", "synke-0001",
                        "SYNTHETIC WANJIRU", "Testtraveller", "1992-02-14", null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("LINKED_EXISTING"))
                .andExpect(jsonPath("$.guest.id").value(guestId));

        // Same document, different date of birth: refused without revealing the stored details.
        String conflict = mvc.perform(register(facilityB, TestUsers.managerB(), "PASSPORT", "KEN", "SYNKE0001",
                        "Someone", "Else", "1970-01-01", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("guest.identity-mismatch"))
                .andReturn().getResponse().getContentAsString();
        assertThat(conflict).doesNotContain("Wanjiru").doesNotContain("1992-02-14");
        Long events = jdbc.sql("""
                SELECT count(*) FROM security.security_events
                WHERE event_type = 'SCOPE_VIOLATION' AND detail LIKE 'Known identity document presented%'""")
                .query(Long.class).single();
        assertThat(events).isPositive();
        Long records = jdbc.sql("SELECT count(*) FROM identity.facility_guests WHERE guest_id = :id::uuid")
                .param("id", guestId).query(Long.class).single();
        assertThat(records).isEqualTo(2);
    }

    // ---- Verification outcomes ----------------------------------------------------------------------

    @Test
    void mismatchCanBeCorrectedThenTheRecordIsLocked() throws Exception {
        String response = mvc.perform(register(facilityA, TestUsers.receptionist(), "NATIONAL_ID", "RWA",
                        "9990000000000003", "Synthetic Ganza", "EXAMPEL", "2001-01-30", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guest.verification.status").value("MISMATCH"))
                .andExpect(jsonPath("$.attempt.outcome").value("MISMATCH"))
                .andReturn().getResponse().getContentAsString();
        String guestId = JsonPath.read(response, "$.guest.id");
        int version = JsonPath.read(response, "$.guest.version");

        String correction = """
                {"version":%d,"givenNames":"Synthetic Ganza","surname":"EXAMPLE","dateOfBirth":"2001-01-30",
                 "sex":"MALE","nationality":"RWA"}""";
        mvc.perform(json(put("/api/v1/facilities/{f}/guests/{g}/identity", facilityA, guestId), TestUsers.receptionist(),
                        correction.formatted(version + 99)))
                .andExpect(status().isConflict());
        String corrected = mvc.perform(json(put("/api/v1/facilities/{f}/guests/{g}/identity", facilityA, guestId),
                        TestUsers.receptionist(), correction.formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guest.surname").value("EXAMPLE"))
                .andExpect(jsonPath("$.guest.verification.status").value("VERIFIED"))
                .andReturn().getResponse().getContentAsString();
        int newVersion = JsonPath.read(corrected, "$.guest.version");
        mvc.perform(json(put("/api/v1/facilities/{f}/guests/{g}/identity", facilityA, guestId), TestUsers.receptionist(),
                        correction.formatted(newVersion)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("guest.verified-immutable"));

        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}/verifications", facilityA, guestId).with(TestUsers.receptionist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].outcome").value("VERIFIED"))
                .andExpect(jsonPath("$[1].outcome").value("MISMATCH"));
    }

    @Test
    void unavailableUnsupportedAndUnknownDocumentsStayUnverified() throws Exception {
        String unavailable = mvc.perform(register(facilityA, TestUsers.managerA(), "NATIONAL_ID", "RWA",
                        "9999999999999999", "Test", "OUTAGE", "1980-01-01", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guest.verification.status").value("UNVERIFIED"))
                .andExpect(jsonPath("$.attempt.outcome").value("UNAVAILABLE"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/facilities/{f}/guests/{g}/verification", facilityA,
                        (String) JsonPath.read(unavailable, "$.guest.id")).with(TestUsers.managerA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attempt.outcome").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.guest.verification.status").value("UNVERIFIED"));

        mvc.perform(register(facilityA, TestUsers.managerA(), "REFUGEE_ID", "RWA", "R" + randomDigits(8),
                        "Test", "REFUGEE", "1995-06-01", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attempt.outcome").value("NOT_SUPPORTED"))
                .andExpect(jsonPath("$.guest.verification.status").value("UNVERIFIED"))
                .andExpect(jsonPath("$.guest.verification.source").doesNotExist());

        mvc.perform(register(facilityA, TestUsers.managerA(), "NATIONAL_ID", "RWA", "9991" + randomDigits(12),
                        "Test", "UNKNOWN", "1990-01-01", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guest.verification.status").value("NOT_FOUND"));
    }

    // ---- Validation and facility state --------------------------------------------------------------

    @Test
    void invalidInputIsRejectedPerFieldWithoutEchoingIt() throws Exception {
        String body = mvc.perform(register(facilityA, TestUsers.managerA(), "NATIONAL_ID", "RWA", "12345",
                        "Test", "PERSON", "1990-01-01", null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("documentNumber"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("12345");

        mvc.perform(register(facilityA, TestUsers.managerA(), "PASSPORT", "KEN", "SYN" + randomDigits(6),
                        "Test", "PERSON", LocalDate.now().plusDays(2).toString(), null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("dateOfBirth"));
        mvc.perform(register(facilityA, TestUsers.managerA(), "PASSPORT", "XXX", "SYN" + randomDigits(6),
                        "Test", "PERSON", "1990-01-01", null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("issuingCountry"));
        mvc.perform(register(facilityA, TestUsers.managerA(), "PASSPORT", "KEN", "SYN" + randomDigits(6),
                        "Test", "PERSON", "1990-01-01", "{\"phone\":\"call me\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void facilitiesThatAreNotActiveCannotRegisterGuests() throws Exception {
        String businessId = registerBusiness(TestUsers.managerA());
        String pending = registerFacility(TestUsers.managerA(), businessId);
        mvc.perform(register(pending, TestUsers.managerA(), "PASSPORT", "DEU", "SYNDE0001", "Synthetic Lena",
                        "TESTTRAVELLER", "1988-09-09", null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("guest.facility-not-operational"));
    }

    // ---- Access scoping ---------------------------------------------------------------------------

    @Test
    void guestsAreVisibleOnlyThroughFacilitiesTheUserWorksAt() throws Exception {
        String response = mvc.perform(register(facilityA, TestUsers.managerA(), "RESIDENCE_PERMIT", "RWA", "SYNRP0001",
                        "Synthetic Daniel", "TESTRESIDENT", "1983-05-05", "{\"phone\":\"+250788000111\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guest.verification.status").value("VERIFIED"))
                .andReturn().getResponse().getContentAsString();
        String guestId = JsonPath.read(response, "$.guest.id");

        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facilityA, guestId).with(TestUsers.receptionist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+250788000111"));
        mvc.perform(get("/api/v1/facilities/{f}/guests", facilityA).param("name", "testres").with(TestUsers.receptionist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(guestId));
        mvc.perform(get("/api/v1/facilities/{f}/guests/by-document", facilityA).with(TestUsers.managerA())
                        .param("documentType", "RESIDENCE_PERMIT").param("issuingCountry", "RWA")
                        .param("documentNumber", "synrp 0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(guestId));

        // Another hotel: neither through its own facility nor through facility A.
        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facilityB, guestId).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facilityA, guestId).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities/{f}/guests/by-document", facilityB).with(TestUsers.managerB())
                        .param("documentType", "RESIDENCE_PERMIT").param("issuingCountry", "RWA")
                        .param("documentNumber", "SYNRP0001"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities/{f}/guests", facilityB).param("name", "testres").with(TestUsers.managerB()))
                .andExpect(jsonPath("$.items", hasSize(0)));

        // Institutions and administrators get no guest data from this API.
        for (RequestPostProcessor user : List.of(TestUsers.rnpKigaliSupervisor(), TestUsers.rraAnalyst(),
                TestUsers.platformAdmin(), TestUsers.securityAuditor())) {
            mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facilityA, guestId).with(user))
                    .andExpect(status().isForbidden());
        }

        // Revoked staff lose access immediately.
        String assignment = jdbc.sql("""
                SELECT id::text FROM accommodation.facility_users
                WHERE facility_id = :f::uuid AND user_subject = :s AND active""")
                .param("f", facilityA).param("s", TestUsers.RECEPTIONIST).query(String.class).single();
        mvc.perform(post("/api/v1/facilities/{f}/staff/{a}/revocation", facilityA, assignment).with(TestUsers.managerA()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/facilities/{f}/guests/{g}", facilityA, guestId).with(TestUsers.receptionist()))
                .andExpect(status().isNotFound());

        Long denied = jdbc.sql("""
                SELECT count(*) FROM audit.audit_logs
                WHERE action IN ('GUEST_ACCESS', 'GUEST_SEARCH') AND outcome = 'DENIED'""").query(Long.class).single();
        assertThat(denied).isGreaterThanOrEqualTo(3);
    }

    @Test
    void contactUpdatesUseOptimisticLocking() throws Exception {
        String response = mvc.perform(register(facilityA, TestUsers.managerA(), "PASSPORT", "DEU", "SYNDE0001",
                        "Synthetic Lena", "TESTTRAVELLER", "1988-09-09", null))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String guestId = JsonPath.read(response, "$.guest.id");
        int version = JsonPath.read(response, "$.guest.version");
        String update = "{\"version\":%d,\"contact\":{\"phone\":\"+49 30 1234567\",\"email\":\"lena@example.test\"}}";
        mvc.perform(json(put("/api/v1/facilities/{f}/guests/{g}/contact", facilityA, guestId), TestUsers.managerA(),
                        update.formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("lena@example.test"));
        mvc.perform(json(put("/api/v1/facilities/{f}/guests/{g}/contact", facilityA, guestId), TestUsers.managerA(),
                        update.formatted(version)))
                .andExpect(status().isConflict());
    }

    @Test
    void workplacesListOnlyAssignedFacilities() throws Exception {
        String body = mvc.perform(get("/api/v1/workplaces").with(TestUsers.receptionist()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Boolean> operationalA = JsonPath.read(body, "$[?(@.facilityId == '%s')].operational".formatted(facilityA));
        List<Object> atB = JsonPath.read(body, "$[?(@.facilityId == '%s')]".formatted(facilityB));
        assertThat(operationalA).containsExactly(true);
        assertThat(atB).isEmpty();
        mvc.perform(get("/api/v1/workplaces").with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isForbidden());
        String countries = mvc.perform(get("/api/v1/reference/countries").with(TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> rwanda = JsonPath.read(countries, "$[?(@.code == 'RWA')].name");
        assertThat(rwanda).containsExactly("Rwanda");
    }

    // ---- Helpers -----------------------------------------------------------------------------------

    private MockHttpServletRequestBuilder register(String facilityId, RequestPostProcessor user, String type,
                                                   String country, String number, String given, String surname,
                                                   String dob, String contact) {
        return json(post("/api/v1/facilities/{id}/guests", facilityId), user, """
                {"identity":{"documentType":"%s","issuingCountry":"%s","documentNumber":"%s","givenNames":"%s",
                 "surname":"%s","dateOfBirth":"%s","sex":"UNSPECIFIED","nationality":"%s"},"contact":%s}"""
                .formatted(type, country, number, given, surname, dob, country.equals("XXX") ? "RWA" : country,
                        contact == null ? "null" : contact));
    }

    private String activeFacility(RequestPostProcessor manager) throws Exception {
        String facilityId = registerFacility(manager, registerBusiness(manager));
        String licenseId = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{id}/licenses", facilityId), manager,
                        """
                        {"licenseType":"OPERATING_LICENSE","licenseNumber":"GUEST-IT-%s",
                         "issuingAuthority":"Test Licensing Authority","issuedOn":"%s","expiresOn":"%s"}"""
                                .formatted(randomDigits(9), LocalDate.now().minusMonths(1), LocalDate.now().plusYears(1))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                        TestUsers.rnpKigaliSupervisor(), "{\"decision\":\"VERIFIED\",\"note\":\"Guest IT setup\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/api/v1/facilities/{id}/status-transitions", facilityId), TestUsers.rnpKigaliSupervisor(),
                        "{\"targetStatus\":\"ACTIVE\",\"reason\":\"Guest IT setup activation\"}"))
                .andExpect(status().isOk());
        return facilityId;
    }

    private String registerBusiness(RequestPostProcessor user) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/businesses"), user,
                        "{\"tin\":\"7" + randomDigits(8) + "\",\"legalName\":\"Guest IT Business Ltd\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private String registerFacility(RequestPostProcessor user, String businessId) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), user, """
                        {"name":"Guest IT Hotel %s","categoryCode":"HOTEL","districtCode":"12","sector":"Kimironko",
                         "declaredRoomCount":10,"declaredBedCapacity":20,"managerName":"Test Manager",
                         "managerPhone":"+250788000000"}""".formatted(randomDigits(6))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, RequestPostProcessor user,
                                                      String body) {
        return builder.with(user).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String randomDigits(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(ThreadLocalRandom.current().nextInt(10));
        }
        return sb.toString();
    }
}
