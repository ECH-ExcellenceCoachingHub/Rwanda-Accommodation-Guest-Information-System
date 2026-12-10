package rw.ragis.shared.web;

import org.slf4j.MDC;

/** Correlation id propagated through logs, audit records and error responses. */
public final class RequestCorrelation {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "correlationId";

    private RequestCorrelation() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
