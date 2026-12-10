package rw.ragis.shared.web;

import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import rw.ragis.shared.error.BusinessRuleException;

/**
 * Restricts client-supplied sort keys to an explicit allow-list mapped to entity properties, so
 * clients cannot sort (and thereby probe) on arbitrary or sensitive attributes.
 */
public final class SortPolicy {

    private final Map<String, String> allowed;
    private final Sort defaultSort;

    public SortPolicy(Map<String, String> allowed, Sort defaultSort) {
        this.allowed = Map.copyOf(allowed);
        this.defaultSort = defaultSort;
    }

    public Pageable apply(Pageable requested) {
        if (requested.getSort().isUnsorted()) {
            return PageRequest.of(requested.getPageNumber(), requested.getPageSize(), defaultSort);
        }
        Sort sort = Sort.unsorted();
        for (Sort.Order order : requested.getSort()) {
            String property = allowed.get(order.getProperty());
            if (property == null) {
                throw new BusinessRuleException("request.invalid-sort",
                        "Sorting is supported on: " + String.join(", ", allowed.keySet()));
            }
            sort = sort.and(Sort.by(order.getDirection(), property));
        }
        return PageRequest.of(requested.getPageNumber(), requested.getPageSize(), sort);
    }
}
