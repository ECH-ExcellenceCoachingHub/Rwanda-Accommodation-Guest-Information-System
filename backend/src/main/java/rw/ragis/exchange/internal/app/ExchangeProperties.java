package rw.ragis.exchange.internal.app;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import rw.ragis.exchange.internal.domain.RequestCategory;
import rw.ragis.security.RagisRole;

/**
 * The approval workflow per request category (assumption A-19). It must follow the agreements
 * between the institutions, so it is configuration: who may request, who may review, how long a
 * request may wait for review, how long approved data stays available, and the longest period a
 * request may cover. Categories without configuration use the defaults below.
 */
@ConfigurationProperties("ragis.exchange")
public record ExchangeProperties(Map<RequestCategory, Workflow> workflows) {

    public record Workflow(Set<RagisRole> requesterRoles, Set<RagisRole> reviewerRoles, Integer reviewDays,
                           Integer validityDays, Integer maxPeriodDays) {

        public Workflow {
            requesterRoles = requesterRoles == null ? Set.of() : Set.copyOf(requesterRoles);
            reviewerRoles = reviewerRoles == null ? Set.of() : Set.copyOf(reviewerRoles);
            reviewDays = reviewDays == null ? 14 : reviewDays;
            validityDays = validityDays == null ? 7 : validityDays;
            maxPeriodDays = maxPeriodDays == null ? 92 : maxPeriodDays;
            if (reviewDays < 1 || validityDays < 1 || maxPeriodDays < 1) {
                throw new IllegalStateException("Information-exchange workflow durations must be positive");
            }
            if (reviewerRoles.stream().anyMatch(r -> r.name().startsWith("HOTEL_") || r == RagisRole.PLATFORM_ADMIN)) {
                throw new IllegalStateException("Hotel roles and platform administrators cannot review information requests");
            }
        }
    }

    private static final Map<RequestCategory, Workflow> DEFAULTS = Map.of(
            RequestCategory.GUEST_STAY_HISTORY, new Workflow(
                    Set.of(RagisRole.RNP_OFFICER, RagisRole.RNP_SUPERVISOR), Set.of(RagisRole.RNP_SUPERVISOR), 14, 7, 366),
            RequestCategory.FACILITY_STAY_RECORDS, new Workflow(
                    Set.of(RagisRole.RRA_ANALYST, RagisRole.RRA_SUPERVISOR, RagisRole.RNP_OFFICER, RagisRole.RNP_SUPERVISOR),
                    Set.of(RagisRole.RNP_SUPERVISOR), 14, 14, 92));

    public ExchangeProperties {
        Map<RequestCategory, Workflow> merged = new EnumMap<>(RequestCategory.class);
        merged.putAll(DEFAULTS);
        if (workflows != null) {
            merged.putAll(workflows);
        }
        workflows = Map.copyOf(merged);
    }

    public Workflow workflow(RequestCategory category) {
        return workflows.get(category);
    }
}
