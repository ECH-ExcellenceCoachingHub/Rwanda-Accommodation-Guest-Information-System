package rw.ragis.hotelops.internal.app;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.hotelops.StayRecords;

@Component
class StayRecordsAdapter implements StayRecords {

    private static final String STAYS = """
            SELECT s.id, s.facility_id, s.guest_id, s.status, s.purpose, s.checked_in_at, s.checked_out_at,
                   s.expected_check_out_date
              FROM hotel_ops.stays s
             WHERE s.status <> 'VOIDED' AND s.checked_in_at < :to
               AND (s.checked_out_at IS NULL OR s.checked_out_at > :from)
            """;

    private final JdbcClient jdbc;

    StayRecordsAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StayRecord> forGuest(UUID guestId, Collection<UUID> facilityIds, Instant from, Instant to) {
        if (facilityIds.isEmpty()) {
            return List.of();
        }
        return load(jdbc.sql(STAYS + " AND s.guest_id = :g AND s.facility_id IN (:f) ORDER BY s.checked_in_at")
                .param("g", guestId).param("f", List.copyOf(facilityIds)), from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StayRecord> forFacility(UUID facilityId, Instant from, Instant to) {
        return load(jdbc.sql(STAYS + " AND s.facility_id = :f ORDER BY s.checked_in_at").param("f", facilityId), from, to);
    }

    private List<StayRecord> load(JdbcClient.StatementSpec spec, Instant from, Instant to) {
        record Row(UUID id, UUID facilityId, UUID guestId, String status, String purpose, Instant in, Instant out,
                   java.time.LocalDate expected) {
        }
        List<Row> rows = spec.param("from", ts(from)).param("to", ts(to)).query((rs, n) -> new Row(
                rs.getObject("id", UUID.class), rs.getObject("facility_id", UUID.class),
                rs.getObject("guest_id", UUID.class), rs.getString("status"), rs.getString("purpose"),
                rs.getObject("checked_in_at", OffsetDateTime.class).toInstant(),
                rs.getObject("checked_out_at", OffsetDateTime.class) == null ? null
                        : rs.getObject("checked_out_at", OffsetDateTime.class).toInstant(),
                rs.getObject("expected_check_out_date", java.time.LocalDate.class))).list();
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<String>> rooms = new HashMap<>();
        jdbc.sql("""
                SELECT ra.stay_id, r.room_number FROM hotel_ops.room_assignments ra
                  JOIN hotel_ops.rooms r ON r.id = ra.room_id
                 WHERE ra.stay_id IN (:ids) AND NOT ra.voided ORDER BY ra.started_at""")
                .param("ids", rows.stream().map(Row::id).toList())
                .query((rs, n) -> Map.entry(rs.getObject("stay_id", UUID.class), rs.getString("room_number")))
                .list().forEach(e -> rooms.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue()));
        java.time.LocalDate today = java.time.LocalDate.now(RoomNights.RWANDA);
        return rows.stream().map(r -> new StayRecord(r.id(), r.facilityId(), r.guestId(), r.status(), r.purpose(), r.in(),
                r.out(), r.expected(), rooms.getOrDefault(r.id(), List.of()), RoomNights.count(r.in(), r.out(), today)))
                .toList();
    }

    private static OffsetDateTime ts(Instant i) {
        return i.atOffset(ZoneOffset.UTC);
    }
}
