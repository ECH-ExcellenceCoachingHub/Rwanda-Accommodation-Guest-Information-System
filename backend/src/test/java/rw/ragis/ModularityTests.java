package rw.ragis;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Architecture guard: modules may only use each other's public API (top-level package), never
 * {@code internal} packages, and module dependencies must be acyclic.
 */
class ModularityTests {

    @Test
    void moduleBoundariesAreRespected() {
        ApplicationModules.of(RagisApplication.class).verify();
    }
}
