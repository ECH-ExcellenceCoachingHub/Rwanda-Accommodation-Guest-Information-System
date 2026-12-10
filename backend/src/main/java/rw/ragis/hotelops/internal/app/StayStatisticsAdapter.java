package rw.ragis.hotelops.internal.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import rw.ragis.hotelops.StayStatistics;

@Component
class StayStatisticsAdapter implements StayStatistics {

    private final JdbcClient jdbc;

    StayStatisticsAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public DailyFigures daily(UUID facilityId, LocalDate date) {
        Instant start = date.atStartOfDay(RoomNights.RWANDA).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(RoomNights.RWANDA).toInstant();
        long checkIns = count("""
                SELECT count(*) FROM hotel_ops.stays WHERE facility_id = :f AND status <> 'VOIDED'
                  AND checked_in_at >= :s AND checked_in_at < :e""", facilityId, start, end);
        long checkOuts = count("""
                SELECT count(*) FROM hotel_ops.stays WHERE facility_id = :f AND status = 'CHECKED_OUT'
                  AND checked_out_at >= :s AND checked_out_at < :e""", facilityId, start, end);
        List<UUID> inHouse = jdbc.sql("""
                SELECT guest_id FROM hotel_ops.stays WHERE facility_id = :f AND status <> 'VOIDED'
                  AND checked_in_at < :e AND (checked_out_at IS NULL OR checked_out_at >= :e)""")
                .param("f", facilityId).param("e", ts(end)).query(UUID.class).list();
        long occupied = count("""
                SELECT count(DISTINCT ra.room_id) FROM hotel_ops.room_assignments ra
                  JOIN hotel_ops.stays s ON s.id = ra.stay_id
                 WHERE s.facility_id = :f AND NOT ra.voided AND s.status <> 'VOIDED'
                   AND ra.started_at < :e AND (ra.ended_at IS NULL OR ra.ended_at >= :e)""", facilityId, start, end);
        long roomNights = count("""
                SELECT count(DISTINCT ra.room_id) FROM hotel_ops.room_assignments ra
                  JOIN hotel_ops.stays s ON s.id = ra.stay_id
                 WHERE s.facility_id = :f AND NOT ra.voided AND s.status <> 'VOIDED'
                   AND ((ra.started_at < :e AND (ra.ended_at IS NULL OR ra.ended_at >= :e))
                     OR (s.checked_in_at >= :s AND s.checked_out_at < :e AND ra.started_at < :e))""",
                facilityId, start, end);
        long inService = jdbc.sql("SELECT count(*) FROM hotel_ops.rooms WHERE facility_id = :f AND status = 'AVAILABLE'")
                .param("f", facilityId).query(Long.class).single();
        long cancelled = count("""
                SELECT count(*) FROM hotel_ops.stays WHERE facility_id = :f AND status = 'VOIDED'
                  AND voided_at >= :s AND voided_at < :e""", facilityId, start, end);
        long corrections = count("""
                SELECT count(*) FROM hotel_ops.stay_corrections c JOIN hotel_ops.stays s ON s.id = c.stay_id
                 WHERE s.facility_id = :f AND c.corrected_at >= :s AND c.corrected_at < :e""", facilityId, start, end);
        return new DailyFigures(checkIns, checkOuts, inHouse.size(), occupied, inService, roomNights, cancelled,
                corrections, inHouse);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, Long> roomNights(java.util.Collection<UUID> facilityIds, LocalDate from, LocalDate to) {
        java.util.Map<UUID, Long> result = new java.util.HashMap<>();
        if (facilityIds.isEmpty() || to.isBefore(from)) {
            return result;
        }
        jdbc.sql("""
                WITH days AS (
                    SELECT d::date AS day,
                           (d::date)::timestamp AT TIME ZONE 'Africa/Kigali' AS s,
                           (d::date + 1)::timestamp AT TIME ZONE 'Africa/Kigali' AS e
                      FROM generate_series(CAST(:from AS date), CAST(:to AS date), interval '1 day') AS d)
                SELECT facility_id, count(*) AS nights FROM (
                    SELECT DISTINCT s.facility_id, days.day, ra.room_id
                      FROM days
                      JOIN hotel_ops.room_assignments ra ON ra.started_at < days.e AND NOT ra.voided
                      JOIN hotel_ops.stays s ON s.id = ra.stay_id
                     WHERE s.facility_id IN (:ids) AND s.status <> 'VOIDED'
                       AND ((ra.ended_at IS NULL OR ra.ended_at >= days.e)
                         OR (s.checked_in_at >= days.s AND s.checked_out_at < days.e))) occupied
                 GROUP BY facility_id""")
                .param("from", from).param("to", to).param("ids", java.util.List.copyOf(facilityIds))
                .query((rs, n) -> java.util.Map.entry(rs.getObject("facility_id", UUID.class), rs.getLong("nights")))
                .list().forEach(e -> result.put(e.getKey(), e.getValue()));
        return result;
    }

    private long count(String sql, UUID facilityId, Instant start, Instant end) {
        var spec = jdbc.sql(sql).param("f", facilityId).param("e", ts(end));
        if (sql.contains(":s")) {
            spec = spec.param("s", ts(start));
        }
        return spec.query(Long.class).single();
    }

    private static OffsetDateTime ts(Instant i) {
        return i.atOffset(java.time.ZoneOffset.UTC);
    }
}
