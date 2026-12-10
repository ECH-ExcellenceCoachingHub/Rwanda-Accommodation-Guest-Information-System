package rw.ragis.security.internal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import rw.ragis.security.CurrentUser;
import rw.ragis.security.RagisPrincipal;
import rw.ragis.security.RagisRole;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
class MeController {

    private final CurrentUser currentUser;

    MeController(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    record MeResponse(String subject, String username, String institution, List<String> roles,
                      String jurisdictionProvince, String jurisdictionDistrict) {
    }

    @GetMapping("/me")
    @Operation(summary = "Effective identity, institution, roles and jurisdiction of the caller")
    MeResponse me() {
        RagisPrincipal p = currentUser.get();
        return new MeResponse(p.subject(), p.username(), p.institution() == null ? null : p.institution().name(),
                p.roles().stream().map(RagisRole::name).sorted().toList(),
                p.jurisdiction().province(), p.jurisdiction().district());
    }
}
