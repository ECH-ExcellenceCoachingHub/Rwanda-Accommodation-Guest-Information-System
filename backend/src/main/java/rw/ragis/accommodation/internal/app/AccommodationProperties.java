package rw.ragis.accommodation.internal.app;

import java.math.BigDecimal;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import rw.ragis.security.RagisRole;

/**
 * @param verifierRoles                     realm roles acting as the facility verification authority
 * @param activationRequiresVerifiedLicense whether ACTIVE requires a currently valid verified licence
 * @param bounds                            coordinate sanity bounds (Rwanda bounding box)
 */
@ConfigurationProperties("ragis.accommodation")
public record AccommodationProperties(Set<RagisRole> verifierRoles, boolean activationRequiresVerifiedLicense,
                                      Bounds bounds) {

    public record Bounds(BigDecimal minLatitude, BigDecimal maxLatitude, BigDecimal minLongitude,
                         BigDecimal maxLongitude) {

        boolean contains(BigDecimal lat, BigDecimal lon) {
            return lat.compareTo(minLatitude) >= 0 && lat.compareTo(maxLatitude) <= 0
                    && lon.compareTo(minLongitude) >= 0 && lon.compareTo(maxLongitude) <= 0;
        }
    }

    public AccommodationProperties {
        verifierRoles = verifierRoles == null ? Set.of() : Set.copyOf(verifierRoles);
    }
}
