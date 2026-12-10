package rw.ragis.security.internal;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import rw.ragis.shared.web.RequestCorrelation;
import tools.jackson.databind.json.JsonMapper;

/** Writes RFC 9457 problem responses from the security filter chain (outside Spring MVC). */
final class ProblemResponses {

    private ProblemResponses() {
    }

    static void write(HttpServletResponse response, JsonMapper json, HttpStatus status, String code,
                      String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:ragis:problem:" + code));
        problem.setProperty("code", code);
        problem.setProperty("correlationId", RequestCorrelation.current());
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
