package rw.ragis.hotelops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static rw.ragis.Fixtures.json;

import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import rw.ragis.Fixtures;
import rw.ragis.IntegrationTestBase;
import rw.ragis.TestUsers;

/** Room inventory and stays against a real database, including its exclusion constraints. */
class HotelOperationsIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    private Fixtures fixtures;
    private String facility;
    private String single;   // room for 1 guest
    private String twin;     // room for 2 guests
    private String guest;

    @BeforeEach
    void setUp() throws Exception {
        fixtures = new Fixtures(mvc);
        facility = fixtures.activeFacility(TestUsers.managerA(), 3);
        fixtures.assignReceptionist(facility, TestUsers.managerA());
        String category = createCategory("Standard", 2);
        single = createRoom(category, "101", 1);
        twin = createRoom(category, "102", null);
        guest = fixtures.guest(facility, TestUsers.receptionist());
    }

    // ---- Inventory ----------------------------------------------------------------------------------

    @Test
    void inventoryIsManagedByTheManagerWithinTheDeclaredRoomCount() throws Exception {
        mvc.perform(get("/api/v1/facilities/{f}/rooms", facility).with(TestUsers.receptionist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].maxOccupancy").value(2))
                .andExpect(jsonPath("$[1].categoryName").value("Standard"));
        String category = JsonPath.read(mvc.perform(get("/api/v1/facilities/{f}/room-categories", facility)
                .with(TestUsers.receptionist())).andReturn().getResponse().getContentAsString(), "$[0].id");

        mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.receptionist(),
                        roomJson(category, "103", null))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", facility), TestUsers.managerA(),
                        "{\"name\":\"standard\",\"maxOccupancy\":2}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(), roomJson(category, "101", null)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("roomNumber"));

        createRoom(category, "103", null); // third of three declared rooms
        mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(), roomJson(category, "104", null)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("room.exceeds-declared-count"));

        // Retiring a room frees its place in the declared count.
        String room103 = JsonPath.read(mvc.perform(get("/api/v1/facilities/{f}/rooms", facility).with(TestUsers.managerA()))
                .andReturn().getResponse().getContentAsString(), "$[2].id");
        mvc.perform(json(put("/api/v1/facilities/{f}/rooms/{r}/status", facility, room103), TestUsers.managerA(),
                        "{\"version\":0,\"status\":\"RETIRED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RETIRED"));
        createRoom(category, "104", null);
    }

    // ---- Check-in rules -----------------------------------------------------------------------------

    @Test
    void checkInEnforcesRegistrationCapacityRoomStateAndTime() throws Exception {
        String stay = checkIn(guest, single, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stay.status").value("IN_HOUSE"))
                .andExpect(jsonPath("$.stay.currentRoom.roomNumber").value("101"))
                .andExpect(jsonPath("$.stay.guest.documentNumberMasked").isString())
                .andExpect(jsonPath("$.stay.lateEntry").value(false))
                .andReturn().getResponse().getContentAsString();
        assertThat(stay).doesNotContain("documentNumber\":\"FX");

        checkIn(guest, twin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("stay.already-in-house"));
        String second = fixtures.guest(facility, TestUsers.receptionist());
        checkIn(second, single, null).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("room.full"));

        // A guest registered only at another facility cannot be checked in here.
        String other = fixtures.activeFacility(TestUsers.managerB(), 2);
        String outsider = fixtures.guest(other, TestUsers.managerB());
        checkIn(outsider, twin, null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("guestId"));

        // Times: future refused, late entry flagged, beyond the window refused.
        checkIn(second, twin, Instant.now().plus(1, ChronoUnit.HOURS)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("checkedInAt"));
        checkIn(second, twin, Instant.now().minus(80, ChronoUnit.HOURS)).andExpect(status().isUnprocessableContent());
        checkIn(second, twin, Instant.now().minus(2, ChronoUnit.HOURS)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.stay.lateEntry").value(true));

        // Out-of-service rooms take nobody; occupied rooms cannot be taken out of service.
        mvc.perform(json(put("/api/v1/facilities/{f}/rooms/{r}/status", facility, twin), TestUsers.managerA(),
                        "{\"version\":0,\"status\":\"OUT_OF_SERVICE\"}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("room.occupied"));

        mvc.perform(get("/api/v1/facilities/{f}/occupancy", facility).with(TestUsers.receptionist()))
                .andExpect(jsonPath("$.guestsInHouse").value(2))
                .andExpect(jsonPath("$.roomsOccupied").value(2))
                .andExpect(jsonPath("$.roomsInService").value(2));
    }

    // ---- Lifecycle and database integrity -----------------------------------------------------------

    @Test
    void roomChangeCheckOutAndOverlapProtection() throws Exception {
        Instant checkedIn = Instant.now().minus(30, ChronoUnit.HOURS);
        String body = checkIn(guest, single, checkedIn).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String stayId = JsonPath.read(body, "$.stay.id");
        int version = JsonPath.read(body, "$.stay.version");

        String change = "{\"version\":%d,\"roomId\":\"%s\",\"reason\":\"Air conditioning fault\"}";
        mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/room-change", facility, stayId), TestUsers.receptionist(),
                change.formatted(version + 5, twin))).andExpect(status().isConflict());
        body = mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/room-change", facility, stayId),
                        TestUsers.receptionist(), change.formatted(version, twin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stay.currentRoom.roomNumber").value("102"))
                .andExpect(jsonPath("$.rooms", hasSize(2)))
                .andExpect(jsonPath("$.rooms[0].endedAt").isString())
                .andExpect(jsonPath("$.rooms[1].changeReason").value("Air conditioning fault"))
                .andReturn().getResponse().getContentAsString();
        version = JsonPath.read(body, "$.stay.version");

        mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/check-out", facility, stayId), TestUsers.receptionist(),
                        "{\"version\":%d}".formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stay.status").value("CHECKED_OUT"))
                .andExpect(jsonPath("$.stay.currentRoom").doesNotExist())
                .andExpect(jsonPath("$.stay.roomNights").isNumber());
        mvc.perform(get("/api/v1/facilities/{f}/occupancy", facility).with(TestUsers.receptionist()))
                .andExpect(jsonPath("$.guestsInHouse").value(0));

        // The database refuses a second stay of the same guest overlapping the first one.
        checkIn(guest, single, checkedIn.plus(2, ChronoUnit.HOURS)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("stay.overlap"));
        checkIn(guest, single, null).andExpect(status().isCreated());

        // No physical deletes, even directly in SQL as the application role.
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM hotel_ops.stays WHERE id = :id::uuid").param("id", stayId).update())
                .rootCause().hasMessageContaining("permission denied");
    }

    @Test
    void onlyTheManagerVoidsAndVoidedStaysFreeTheRoom() throws Exception {
        String body = checkIn(guest, single, null).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String stayId = JsonPath.read(body, "$.stay.id");
        int version = JsonPath.read(body, "$.stay.version");
        String voidJson = "{\"version\":%d,\"reason\":\"Checked in the wrong guest\"}".formatted(version);

        mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/void", facility, stayId), TestUsers.receptionist(), voidJson))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/void", facility, stayId), TestUsers.managerA(), voidJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stay.status").value("VOIDED"))
                .andExpect(jsonPath("$.stay.voidReason").value("Checked in the wrong guest"))
                .andExpect(jsonPath("$.rooms[0].voided").value(true));

        String second = fixtures.guest(facility, TestUsers.receptionist());
        checkIn(second, single, null).andExpect(status().isCreated());
        checkIn(guest, twin, null).andExpect(status().isCreated());
        Long kept = jdbc.sql("SELECT count(*) FROM hotel_ops.stays WHERE id = :id::uuid").param("id", stayId)
                .query(Long.class).single();
        assertThat(kept).isOne();
    }

    // ---- Corrections ------------------------------------------------------------------------------

    @Test
    void managerCorrectsStayTimesAndThePreviousValuesAreKept() throws Exception {
        Instant arrived = Instant.now().minus(20, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        String body = checkIn(guest, single, arrived).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String stayId = JsonPath.read(body, "$.stay.id");
        int version = JsonPath.read(body, "$.stay.version");
        body = mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/room-change", facility, stayId), TestUsers.receptionist(),
                        "{\"version\":%d,\"roomId\":\"%s\",\"reason\":\"Upgrade\"}".formatted(version, twin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        version = JsonPath.read(body, "$.stay.version");
        body = mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/check-out", facility, stayId), TestUsers.receptionist(),
                        "{\"version\":%d}".formatted(version)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        version = JsonPath.read(body, "$.stay.version");
        String roomChangedAt = JsonPath.read(body, "$.rooms[1].startedAt");

        Instant correctedIn = arrived.minus(1, ChronoUnit.HOURS);
        Instant correctedOut = Instant.parse(roomChangedAt).plus(1, ChronoUnit.SECONDS);
        String times = "{\"version\":%d,\"checkedInAt\":\"%s\",\"checkedOutAt\":\"%s\",\"reason\":\"%s\"}";

        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, stayId), TestUsers.receptionist(),
                times.formatted(version, correctedIn, correctedOut, "Typed the wrong hour"))).andExpect(status().isForbidden());
        // Check-in moved past the room change: refused.
        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, stayId), TestUsers.managerA(),
                        times.formatted(version, Instant.parse(roomChangedAt).plusSeconds(5), Instant.parse(roomChangedAt).plusSeconds(30),
                                "Typed the wrong hour")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.errors[0].field").value("checkedInAt"));
        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, stayId), TestUsers.managerA(),
                        times.formatted(version, correctedIn, correctedOut, "Typed the wrong hour")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stay.checkedInAt").value(correctedIn.toString()))
                .andExpect(jsonPath("$.stay.checkedOutAt").value(correctedOut.toString()))
                .andExpect(jsonPath("$.rooms[0].startedAt").value(correctedIn.toString()))
                .andExpect(jsonPath("$.rooms[1].endedAt").value(correctedOut.toString()))
                .andExpect(jsonPath("$.corrections", hasSize(1)))
                .andExpect(jsonPath("$.corrections[0].previousCheckedInAt").value(arrived.toString()))
                .andExpect(jsonPath("$.corrections[0].reason").value("Typed the wrong hour"));

        // Corrections cannot be altered afterwards, even directly in SQL.
        assertThatThrownBy(() -> jdbc.sql("UPDATE hotel_ops.stay_corrections SET reason = 'changed' WHERE stay_id = :id::uuid")
                .param("id", stayId).update()).rootCause().hasMessageMatching("(?s).*(permission denied|append-only).*");
    }

    @Test
    void correctionsStayWithinTheRecordingWindowAndRespectOtherStays() throws Exception {
        Instant firstIn = Instant.now().minus(30, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        String body = checkIn(guest, single, firstIn).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String first = JsonPath.read(body, "$.stay.id");
        int v1 = JsonPath.read(body, "$.stay.version");
        Instant firstOut = Instant.now().minus(10, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        body = mvc.perform(json(post("/api/v1/facilities/{f}/stays/{s}/check-out", facility, first), TestUsers.receptionist(),
                "{\"version\":%d,\"checkedOutAt\":\"%s\"}".formatted(v1, firstOut))).andReturn().getResponse().getContentAsString();
        v1 = JsonPath.read(body, "$.stay.version");
        checkIn(guest, single, Instant.now().minus(5, ChronoUnit.HOURS)).andExpect(status().isCreated());

        String times = "{\"version\":%d,\"checkedInAt\":\"%s\",\"checkedOutAt\":\"%s\",\"reason\":\"Correct the departure\"}";
        // Extending the first stay into the second one: refused by the database constraint.
        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, first), TestUsers.managerA(),
                        times.formatted(v1, firstIn, Instant.now().minus(1, ChronoUnit.HOURS))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("stay.overlap"));
        // Moving check-in beyond the 72-hour window: refused.
        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, first), TestUsers.managerA(),
                        times.formatted(v1, Instant.now().minus(80, ChronoUnit.HOURS), firstOut)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors[0].field").value("checkedInAt"));
        // Unchanged times are not recorded as a correction.
        mvc.perform(json(put("/api/v1/facilities/{f}/stays/{s}/times", facility, first), TestUsers.managerA(),
                        times.formatted(v1, firstIn, firstOut)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("stay.correction-unchanged"));
    }

    @Test
    void managerRenamesAndDeactivatesRoomCategories() throws Exception {
        String body = mvc.perform(get("/api/v1/facilities/{f}/room-categories", facility).with(TestUsers.managerA()))
                .andReturn().getResponse().getContentAsString();
        String category = JsonPath.read(body, "$[0].id");
        String other = createCategory("Suite", 2);
        String update = "{\"version\":0,\"name\":\"%s\",\"maxOccupancy\":3,\"active\":%s}";

        mvc.perform(json(put("/api/v1/facilities/{f}/room-categories/{c}", facility, category), TestUsers.receptionist(),
                update.formatted("Deluxe", false))).andExpect(status().isForbidden());
        mvc.perform(json(put("/api/v1/facilities/{f}/room-categories/{c}", facility, category), TestUsers.managerA(),
                        update.formatted("suite", true)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors[0].field").value("name"));
        mvc.perform(json(put("/api/v1/facilities/{f}/room-categories/{c}", facility, category), TestUsers.managerA(),
                        update.formatted("Deluxe", false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Deluxe"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.version").value(1));
        mvc.perform(json(put("/api/v1/facilities/{f}/room-categories/{c}", facility, category), TestUsers.managerA(),
                update.formatted("Deluxe", true))).andExpect(status().isConflict());

        // Inactive categories take no new rooms; existing rooms keep their own occupancy.
        mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(), roomJson(category, "103", null)))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.errors[0].field").value("categoryId"));
        mvc.perform(get("/api/v1/facilities/{f}/rooms", facility).with(TestUsers.managerA()))
                .andExpect(jsonPath("$[1].maxOccupancy").value(2))
                .andExpect(jsonPath("$[1].categoryName").value("Deluxe"));
        createRoom(other, "103", null);
    }

    // ---- Scoping ------------------------------------------------------------------------------------

    @Test
    void stayDataIsLimitedToTheFacilitysStaff() throws Exception {
        checkIn(guest, single, null).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/facilities/{f}/stays", facility).param("status", "IN_HOUSE").with(TestUsers.receptionist()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(get("/api/v1/facilities/{f}/stays", facility).with(TestUsers.managerB()))
                .andExpect(status().isNotFound());
        for (RequestPostProcessor user : new RequestPostProcessor[]{TestUsers.rnpKigaliSupervisor(), TestUsers.rraAnalyst(),
                TestUsers.platformAdmin()}) {
            mvc.perform(get("/api/v1/facilities/{f}/stays", facility).with(user)).andExpect(status().isForbidden());
        }

        // Pending facilities can set up rooms but cannot check guests in.
        String pending = fixtures.pendingFacility(TestUsers.managerA(), 5);
        String category = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", pending),
                        TestUsers.managerA(), "{\"name\":\"Suite\",\"maxOccupancy\":2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String room = JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/rooms", pending), TestUsers.managerA(),
                        roomJson(category, "S1", null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(json(post("/api/v1/facilities/{f}/stays", pending), TestUsers.managerA(), """
                        {"guestId":"%s","roomId":"%s","expectedCheckOutDate":"%s","purpose":"TOURISM"}"""
                        .formatted(guest, room, LocalDate.now().plusDays(1))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("hotel-ops.facility-not-operational"));
    }

    // ---- Helpers ------------------------------------------------------------------------------------

    private ResultActions checkIn(String guestId, String roomId, Instant at) throws Exception {
        return mvc.perform(json(post("/api/v1/facilities/{f}/stays", facility), TestUsers.receptionist(), """
                {"guestId":"%s","roomId":"%s","expectedCheckOutDate":"%s","purpose":"BUSINESS"%s}"""
                .formatted(guestId, roomId, LocalDate.now().plusDays(3), at == null ? "" : ",\"checkedInAt\":\"" + at + "\"")));
    }

    private String createCategory(String name, int maxOccupancy) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/room-categories", facility), TestUsers.managerA(),
                        "{\"name\":\"%s\",\"maxOccupancy\":%d}".formatted(name, maxOccupancy)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private String createRoom(String category, String number, Integer maxOccupancy) throws Exception {
        return JsonPath.read(mvc.perform(json(post("/api/v1/facilities/{f}/rooms", facility), TestUsers.managerA(),
                        roomJson(category, number, maxOccupancy)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static String roomJson(String category, String number, Integer maxOccupancy) {
        return "{\"categoryId\":\"%s\",\"roomNumber\":\"%s\",\"floor\":\"1\"%s}".formatted(category, number,
                maxOccupancy == null ? "" : ",\"maxOccupancy\":" + maxOccupancy);
    }
}
