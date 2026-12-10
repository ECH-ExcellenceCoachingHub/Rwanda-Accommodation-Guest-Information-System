package rw.ragis.hotelops.internal.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxBackdateHours      how far in the past a check-in or check-out may be recorded (late
 *                              entry after an outage or a busy night); assumption A-13
 * @param lateEntryAfterMinutes events recorded later than this after they happened are flagged
 */
@ConfigurationProperties("ragis.hotel-ops")
public record HotelOpsProperties(int maxBackdateHours, int lateEntryAfterMinutes) {

    public HotelOpsProperties {
        if (maxBackdateHours <= 0) {
            maxBackdateHours = 72;
        }
        if (lateEntryAfterMinutes <= 0) {
            lateEntryAfterMinutes = 15;
        }
    }
}
