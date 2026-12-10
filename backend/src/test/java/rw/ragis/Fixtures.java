package rw.ragis;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Builds registry and guest state through the public API, as real users would. */
public final class Fixtures {

    private final MockMvc mvc;

    public Fixtures(MockMvc mvc) {
        this.mvc = mvc;
    }

    /** A business and a facility in Gasabo, still PENDING_VERIFICATION. */
    public String pendingFacility(RequestPostProcessor manager, int declaredRooms) throws Exception {
        String businessId = JsonPath.read(mvc.perform(json(post("/api/v1/businesses"), manager,
                        "{\"tin\":\"6" + digits(8) + "\",\"legalName\":\"Fixture Business Ltd\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        return JsonPath.read(mvc.perform(json(post("/api/v1/businesses/{id}/facilities", businessId), manager, """
                        {"name":"Fixture Hotel %s","categoryCode":"HOTEL","districtCode":"12","sector":"Remera",
                         "declaredRoomCount":%d,"declaredBedCapacity":%d,"managerName":"Fixture Manager",
                         "managerPhone":"+250788000000"}""".formatted(digits(6), declaredRooms, declaredRooms * 2)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    /** A facility activated by the Kigali RNP supervisor after licence verification. */
    public String activeFacility(RequestPostProcessor manager, int declaredRooms) throws Exception {
        String facilityId = pendingFacility(manager, declaredRooms);
        String licenseId = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{id}/licenses", facilityId), manager, """
                        {"licenseType":"OPERATING_LICENSE","licenseNumber":"FIX-%s",
                         "issuingAuthority":"Test Licensing Authority","issuedOn":"%s","expiresOn":"%s"}"""
                        .formatted(digits(9), LocalDate.now().minusMonths(1), LocalDate.now().plusYears(1))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(json(post("/api/v1/facilities/{f}/licenses/{l}/decision", facilityId, licenseId),
                        TestUsers.rnpKigaliSupervisor(), "{\"decision\":\"VERIFIED\",\"note\":\"Fixture\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/api/v1/facilities/{id}/status-transitions", facilityId), TestUsers.rnpKigaliSupervisor(),
                        "{\"targetStatus\":\"ACTIVE\",\"reason\":\"Fixture activation\"}"))
                .andExpect(status().isOk());
        return facilityId;
    }

    public void assignReceptionist(String facilityId, RequestPostProcessor manager) throws Exception {
        mvc.perform(json(post("/api/v1/facilities/{id}/staff", facilityId), manager, """
                        {"userSubject":"%s","displayName":"Fixture Receptionist","facilityRole":"RECEPTIONIST"}"""
                        .formatted(TestUsers.RECEPTIONIST)))
                .andExpect(status().isCreated());
    }

    /** An unverified guest (refugee ID: no verification service) registered at the facility. */
    public String guest(String facilityId, RequestPostProcessor user) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{id}/guests", facilityId), user, """
                        {"identity":{"documentType":"REFUGEE_ID","issuingCountry":"RWA","documentNumber":"FX%s",
                         "givenNames":"Fixture","surname":"GUEST%s","dateOfBirth":"1990-01-01","sex":"UNSPECIFIED",
                         "nationality":"COD"}}""".formatted(digits(10), digits(4))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.guest.id");
    }

    public static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, RequestPostProcessor user,
                                                     String body) {
        return builder.with(user).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    public static String digits(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(ThreadLocalRandom.current().nextInt(10));
        }
        return sb.toString();
    }
}
