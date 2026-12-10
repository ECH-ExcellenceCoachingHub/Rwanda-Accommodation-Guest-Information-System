package rw.ragis.taxintel.internal.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tolerances for tax intelligence indicators (assumption A-20).
 *
 * @param differenceTolerancePct relative difference tolerated before an indicator is raised
 * @param minimumRoomNights      below this many reported room-nights no declaration indicator is raised
 */
@ConfigurationProperties("ragis.tax-intelligence")
public record TaxIntelProperties(Integer differenceTolerancePct, Integer minimumRoomNights) {

    public TaxIntelProperties {
        differenceTolerancePct = differenceTolerancePct == null ? 10 : differenceTolerancePct;
        minimumRoomNights = minimumRoomNights == null ? 10 : minimumRoomNights;
        if (differenceTolerancePct < 0 || differenceTolerancePct > 100 || minimumRoomNights < 0) {
            throw new IllegalStateException("Invalid ragis.tax-intelligence settings");
        }
    }
}
