package rw.ragis.hotelops.internal.app;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Room-nights of a stay, counted on local calendar dates in Rwanda: each night between the
 * check-in date and the check-out date counts once. A stay that checks out on the day it checked
 * in is a day use (0 nights). Open stays are counted up to {@code today}. (Assumption A-14.)
 */
public final class RoomNights {

    public static final ZoneId RWANDA = ZoneId.of("Africa/Kigali");

    private RoomNights() {
    }

    public static long count(Instant checkedInAt, Instant checkedOutAt, LocalDate today) {
        LocalDate from = checkedInAt.atZone(RWANDA).toLocalDate();
        LocalDate to = checkedOutAt == null ? today : checkedOutAt.atZone(RWANDA).toLocalDate();
        return Math.max(0, ChronoUnit.DAYS.between(from, to));
    }

    public static LocalDate localDate(Instant instant) {
        return instant.atZone(RWANDA).toLocalDate();
    }
}
