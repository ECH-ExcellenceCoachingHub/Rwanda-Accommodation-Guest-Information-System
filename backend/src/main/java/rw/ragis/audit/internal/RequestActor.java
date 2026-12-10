package rw.ragis.audit.internal;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Who performed the action and from where. Read straight from the Spring Security context so the
 * audit module stays independent of the security module (which itself records security events).
 */
record RequestActor(String subject, String username, String institution, String roles, String clientIp,
                    String requestPath) {

    static RequestActor current() {
        String subject = null;
        String username = null;
        String institution = null;
        String roles = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            Map<String, Object> claims = jwt.getTokenAttributes();
            subject = jwt.getToken().getSubject();
            username = truncate(asString(claims.get("preferred_username")), 128);
            institution = truncate(asString(claims.get("institution")), 16);
            roles = truncate(jwt.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                    .filter(a -> a.startsWith("ROLE_")).map(a -> a.substring(5)).sorted()
                    .collect(Collectors.joining(",")), 256);
        } else if (auth != null && auth.isAuthenticated()) {
            subject = truncate(auth.getName(), 64);
        }
        String ip = null;
        String path = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            ip = truncate(request.getRemoteAddr(), 45);
            path = truncate(request.getMethod() + " " + request.getRequestURI(), 255);
        }
        return new RequestActor(truncate(subject, 64), username, institution, roles, ip, path);
    }

    private static String asString(Object value) {
        if (value instanceof List<?> list) {
            return list.isEmpty() ? null : String.valueOf(list.getFirst());
        }
        return value == null ? null : value.toString();
    }

    static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
