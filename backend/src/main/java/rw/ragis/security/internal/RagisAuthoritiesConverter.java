package rw.ragis.security.internal;

import java.util.Collection;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;

/** Maps a validated JWT to {@code ROLE_*} authorities using the institution-consistent role set. */
public class RagisAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        RagisPrincipal principal = RagisPrincipal.fromClaims(jwt.getClaims());
        return principal.roles().stream().map(RagisRole::authority)
                .<GrantedAuthority>map(SimpleGrantedAuthority::new).toList();
    }
}
