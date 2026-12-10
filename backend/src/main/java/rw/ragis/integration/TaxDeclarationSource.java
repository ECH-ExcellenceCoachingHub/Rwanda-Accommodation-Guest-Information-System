package rw.ragis.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Port to RRA tax declaration information for accommodation businesses. No live adapter exists:
 * it needs an authorised interface and a data-sharing agreement. Development uses an ILLUSTRATIVE
 * dataset whose every result says so in {@code source}; it is never real RRA data.
 */
public interface TaxDeclarationSource {

    DeclarationResult accommodationDeclaration(String tin, YearMonth period);

    enum Status { FOUND, NOT_FOUND, UNAVAILABLE }

    /** @param source where the data came from, e.g. {@code MOCK_RRA_DECLARATIONS_ILLUSTRATIVE} */
    record DeclarationResult(Status status, Declaration declaration, String source) {

        public boolean illustrative() {
            return source != null && source.contains("ILLUSTRATIVE");
        }
    }

    /**
     * @param declaredRoomNights            room-nights sold as declared, if the declaration states them
     * @param declaredAccommodationTurnover accommodation turnover as declared, in {@code currency}
     */
    record Declaration(String tin, YearMonth period, Long declaredRoomNights, BigDecimal declaredAccommodationTurnover,
                       String currency, LocalDate filedOn) {
    }
}
