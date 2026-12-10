package rw.ragis.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Access to the authenticated {@link RagisPrincipal} for the current request. */
@Component
public class CurrentUser {

    public RagisPrincipal get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return RagisPrincipal.fromClaims(jwt.getToken().getClaims());
        }
        throw new AuthenticationCredentialsNotFoundException("No authenticated RAGIS user");
    }
}
