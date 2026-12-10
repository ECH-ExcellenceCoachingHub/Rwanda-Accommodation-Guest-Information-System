package rw.ragis.accommodation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

class AccommodationRegistryIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    // ---- TIN lookup (mock integration) ------------------------------------------------------

    @Test
    void tinLookupReturnsClearlyLabelledSyntheticData() throws Exception {
        mvc.perform(get("/api/v1/businesses/tin-lookup").param("tin", "999000002").with(TestUsers.managerA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FOUND"))
                .andExpect(jsonPath("$.source").value("MOCK_RRA_SYNTHETIC"))
                .andExpect(jsonPath("$.syntheticData").value(true))
                .andExpect(jsonPath("$.taxpayer.legalName").value(startsWith("SYNTHETIC")))
                .andExpect(jsonPath("$.notice").value(startsWith("A taxpayer registry match")));

        mvc.perform(get("/api/v1/businesses/tin-lookup").param("tin", "999999999").with(TestUsers.managerA()))
                .andExpect(jsonPath("$.status").value("UNAVAILABLE"));

        mvc.perform(get("/api/v1/businesses/tin-lookup").param("tin", "12345").with(TestUsers.managerA()))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/businesses/tin-lookup").param("tin", "999000002").with(TestUsers.receptionist()))
                .andExpect(status().isForbidden());

        Long logged = jdbc.sql("SELECT count(*) FROM integration.integration_logs WHERE provider = 'RRA_TAXPAYER_REGISTRY'")
                .query(Long.class).single();
        assertThat(logged).isGreaterThanOrEqualTo(2);
        Long leaked = jdbc.sql("SELECT count(*) FROM integration.integration_logs WHERE subject_ref_hash LIKE '%999000002%'")
                .query(Long.class).single();
        assertThat(leaked).isZero();
    }

    @Test
    void registryDataTakesPrecedenceAndDuplicatesAreRejected() throws Exception {
        mvc.perform(json(post("/api/v1/businesses"), TestUsers.managerA(), """
                        {"tin":"999000001","legalName":"Typed Name That Must Be Ignored","contactPhone":"+250 788 000 001"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.legalName").value("SYNTHETIC Hospitality Holdings Ltd (TEST DATA)"))
                .andExpect(jsonPath("$.tinVerificationStatus").value("REGISTRY_MATCHED"))
                .andExpect(jsonPath("$.syntheticRegistryData").value(true));

        mvc.perform(json(post("/api/v1/businesses"), TestUsers.managerB(), """
                        {"tin":"999000001"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("business.tin-already-registered"));
    }

    @Test
    void unconfirmedTinRequiresManualLegalName() throws Exception {
        String tin = randomTin();
        mvc.perform(json(post("/api/v1/businesses"), TestUsers.managerA(), "{\"tin\":\"" + tin + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("business.legal-name-required"));

        mvc.perform(json(post("/api/v1/businesses"), TestUsers.managerA(),
                        "{\"tin\":\"" + tin + "\",\"legalName\":\"Manual Test Business\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tinVerificationStatus").value("NOT_FOUND_IN_REGISTRY"));
    }

    // ---- Facility registration, scoping and verification --------------------------------------

    @Test
    void facilityVisibilityFollowsAssignmentAndJurisdiction() throws Exception {
        String businessId = registerBusiness(TestUsers.managerA());
        String facilityId = registerFacility(TestUsers.managerA(), businessId, "12"); // Gasabo, Kigali City

        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.managerA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$.facilityCode").value(startsWith("RGF-")))
                .andExpect(jsonPath("$.address.districtName").value("Gasabo"))
                .andExpect(jsonPath("$.address.provinceName").value("Kigali City"));

        // Another hotel cannot see it - and cannot tell that it exists.
        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities").with(TestUsers.managerB()))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(facilityId))));
        mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), TestUsers.managerB(),
                        facilityJson("Hijack", "12")))
                .andExpect(status().isNotFound());

        // RNP: inside jurisdiction yes, outside no, unset jurisdiction nothing at all.
        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.rnpGasaboOfficer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.rnpNorthernSupervisor()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/facilities").with(TestUsers.rnpWithoutJurisdiction()))
                .andExpect(jsonPath("$.totalItems").value(0));

        // Dashboard statistics follow the same scope.
        mvc.perform(get("/api/v1/facilities/statistics").with(TestUsers.rnpWithoutJurisdiction()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/facilities/statistics").with(TestUsers.rnpGasaboOfficer()))
                .andExpect(jsonPath("$.byStatus.PENDING_VERIFICATION").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        // RRA sees the registry (no guest data here); the security auditor does not.
        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.rraAnalyst()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/facilities").with(TestUsers.securityAuditor()))
                .andExpect(jsonPath("$.totalItems").value(0));

        Long denied = jdbc.sql("""
                        SELECT count(*) FROM audit.audit_logs
                        WHERE action = 'FACILITY_VIEWED' AND outcome = 'DENIED' AND resource_id = :id""")
                .param("id", facilityId).query(Long.class).single();
        assertThat(denied).isGreaterThanOrEqualTo(2);
    }

    @Test
    void activationRequiresVerifiedLicenceFromAuthorityWithJurisdiction() throws Exception {
        String businessId = registerBusiness(TestUsers.managerA());
        String facilityId = registerFacility(TestUsers.managerA(), businessId, "13"); // Kicukiro

        mvc.perform(transition(facilityId, "ACTIVE", TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("facility.no-valid-license"));

        String licenseId = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{id}/licenses", facilityId),
                        TestUsers.managerA(), """
                                {"licenseType":"OPERATING_LICENSE","licenseNumber":"TEST-LIC-%s",
                                 "issuingAuthority":"Test Licensing Authority","issuedOn":"%s","expiresOn":"%s"}"""
                                .formatted(randomTin(), LocalDate.now().minusMonths(1), LocalDate.now().plusYears(1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING_VERIFICATION"))
                .andReturn().getResponse().getContentAsString(), "$.id");

        String decision = "{\"decision\":\"VERIFIED\",\"note\":\"Checked against licence register\"}";
        // Out of jurisdiction: invisible. Platform admin: not a verification authority. Officer: not a verifier.
        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                TestUsers.rnpNorthernSupervisor(), decision)).andExpect(status().isNotFound());
        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                TestUsers.platformAdmin(), decision)).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                TestUsers.rnpGasaboOfficer(), decision)).andExpect(status().isNotFound());

        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                        TestUsers.rnpKigaliSupervisor(), decision))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.currentlyValid").value(true));

        mvc.perform(transition(facilityId, "ACTIVE", TestUsers.managerA()))
                .andExpect(status().isForbidden());
        mvc.perform(transition(facilityId, "ACTIVE", TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        // Authorised actor, but REJECTED is not reachable from ACTIVE.
        mvc.perform(transition(facilityId, "REJECTED", TestUsers.rnpKigaliSupervisor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("facility.invalid-transition"));

        mvc.perform(get("/api/v1/facilities/{id}/status-history", facilityId).with(TestUsers.managerA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].toStatus").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$[1].fromStatus").value("PENDING_VERIFICATION"))
                .andExpect(jsonPath("$[1].toStatus").value("ACTIVE"))
                .andExpect(jsonPath("$[1].changedByInstitution").value("RNP"));
    }

    @Test
    void staffAssignmentScopesHotelUsers() throws Exception {
        String businessId = registerBusiness(TestUsers.managerA());
        String facilityId = registerFacility(TestUsers.managerA(), businessId, "12");

        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.receptionist()))
                .andExpect(status().isNotFound());

        String assignmentId = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{id}/staff", facilityId),
                        TestUsers.managerA(), """
                                {"userSubject":"%s","displayName":"Test Receptionist","facilityRole":"RECEPTIONIST"}"""
                                .formatted(TestUsers.RECEPTIONIST)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");

        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.receptionist()))
                .andExpect(status().isOk());
        mvc.perform(json(post("/api/v1/facilities/{id}/staff", facilityId), TestUsers.receptionist(), """
                        {"userSubject":"abc","displayName":"x","facilityRole":"FACILITY_MANAGER"}"""))
                .andExpect(status().isForbidden());

        List<String> managerAssignments = JsonPath.read(mvc.perform(get("/api/v1/facilities/{id}/staff", facilityId)
                        .with(TestUsers.managerA())).andReturn().getResponse().getContentAsString(),
                "$[?(@.facilityRole == 'FACILITY_MANAGER')].id");
        String managerAssignment = managerAssignments.getFirst();
        mvc.perform(post("/api/v1/facilities/{f}/staff/{s}/revocation", facilityId, managerAssignment)
                        .with(TestUsers.managerA()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("staff.last-manager"));

        mvc.perform(post("/api/v1/facilities/{f}/staff/{s}/revocation", facilityId, assignmentId)
                        .with(TestUsers.managerA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/v1/facilities/{id}", facilityId).with(TestUsers.receptionist()))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileUpdateUsesOptimisticLockingAndValidation() throws Exception {
        String businessId = registerBusiness(TestUsers.managerA());
        String facilityId = registerFacility(TestUsers.managerA(), businessId, "12");
        String body = "{\"version\":%d,\"profile\":" + facilityJson("Renamed Test Hotel", "12") + "}";

        mvc.perform(json(put("/api/v1/facilities/{id}", facilityId), TestUsers.managerA(), body.formatted(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed Test Hotel"))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(json(put("/api/v1/facilities/{id}", facilityId), TestUsers.managerA(), body.formatted(0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("request.stale-version"));

        mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), TestUsers.managerA(),
                        facilityJson("Far Away Hotel", "12").replace("-1.944", "-5.000")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("facility.coordinates-out-of-bounds"));
        mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), TestUsers.managerA(),
                        facilityJson("Nowhere Hotel", "99")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("facility.unknown-district"));
        mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), TestUsers.managerA(),
                        facilityJson("", "12")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("request.validation-failed"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    // ---- Authentication and role consistency -----------------------------------------------------

    @Test
    void unauthenticatedRequestsGetProblemResponses() throws Exception {
        mvc.perform(get("/api/v1/facilities"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.code").value("auth.unauthenticated"));
    }

    @Test
    void rolesNotMatchingTheInstitutionAreIgnored() throws Exception {
        mvc.perform(get("/api/v1/auth/me").with(TestUsers.misprovisionedHotelUser()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(0));
        mvc.perform(json(post("/api/v1/businesses"), TestUsers.misprovisionedHotelUser(), "{\"tin\":\"999000003\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void auditLogIsReadableOnlyBySecurityAuditors() throws Exception {
        registerBusiness(TestUsers.managerA());
        mvc.perform(get("/api/v1/audit/logs").param("action", "BUSINESS_REGISTERED").with(TestUsers.securityAuditor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].actorSubject").value(TestUsers.MANAGER_A))
                .andExpect(jsonPath("$.items[0].entryHash").isString());
        mvc.perform(get("/api/v1/audit/logs").with(TestUsers.platformAdmin()))
                .andExpect(status().isForbidden());
        Long securityEvents = jdbc.sql("SELECT count(*) FROM security.security_events WHERE event_type = 'ACCESS_DENIED'")
                .query(Long.class).single();
        assertThat(securityEvents).isPositive();
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private String registerBusiness(RequestPostProcessor user) throws Exception {
        String response = mvc.perform(json(post("/api/v1/businesses"), user,
                        "{\"tin\":\"" + randomTin() + "\",\"legalName\":\"Test Business Ltd\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private String registerFacility(RequestPostProcessor user, String businessId, String district) throws Exception {
        String response = mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), user,
                        facilityJson("Test Hotel " + randomTin(), district)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    private static String facilityJson(String name, String district) {
        return """
                {"name":"%s","categoryCode":"HOTEL","districtCode":"%s","sector":"Test Sector",
                 "latitude":-1.944,"longitude":30.061,"declaredRoomCount":20,"declaredBedCapacity":35,
                 "managerName":"Test Manager","managerPhone":"+250788000000"}""".formatted(name, district);
    }

    private MockHttpServletRequestBuilder transition(String facilityId, String target, RequestPostProcessor user) {
        return json(post("/api/v1/facilities/{id}/status-transitions", facilityId), user,
                "{\"targetStatus\":\"" + target + "\",\"reason\":\"Integration test transition\"}");
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, RequestPostProcessor user,
                                                      String body) {
        return builder.with(user).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String randomTin() {
        return "8" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }
}
