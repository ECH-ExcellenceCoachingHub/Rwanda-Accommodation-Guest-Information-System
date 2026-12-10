package rw.ragis.hotelops;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import rw.ragis.hotelops.internal.app.RoomNights;

class RoomNightsTest {

    @Test
    void countsNightsOnKigaliCalendarDates() {
        // 2026-03-01 14:00 Kigali (12:00 UTC) to 2026-03-04 10:00 Kigali: three nights.
        assertThat(RoomNights.count(Instant.parse("2026-03-01T12:00:00Z"), Instant.parse("2026-03-04T08:00:00Z"),
                LocalDate.parse("2026-12-01"))).isEqualTo(3);
    }

    @Test
    void dayUseIsZeroNights() {
        assertThat(RoomNights.count(Instant.parse("2026-03-01T06:00:00Z"), Instant.parse("2026-03-01T15:00:00Z"),
                LocalDate.parse("2026-12-01"))).isZero();
    }

    @Test
    void usesLocalNotUtcDates() {
        // 23:30 UTC on 1 March is 01:30 on 2 March in Kigali (UTC+2): check-in date is 2 March.
        assertThat(RoomNights.localDate(Instant.parse("2026-03-01T23:30:00Z"))).isEqualTo(LocalDate.parse("2026-03-02"));
        assertThat(RoomNights.count(Instant.parse("2026-03-01T23:30:00Z"), Instant.parse("2026-03-03T08:00:00Z"),
                LocalDate.parse("2026-12-01"))).isEqualTo(1);
    }

    @Test
    void openStaysCountUpToToday() {
        assertThat(RoomNights.count(Instant.parse("2026-03-01T12:00:00Z"), null, LocalDate.parse("2026-03-05")))
                .isEqualTo(4);
        assertThat(RoomNights.count(Instant.parse("2026-03-01T12:00:00Z"), null, LocalDate.parse("2026-03-01")))
                .isZero();
    }
}
