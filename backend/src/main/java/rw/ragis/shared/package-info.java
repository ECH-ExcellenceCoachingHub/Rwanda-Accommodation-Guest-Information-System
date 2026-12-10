/**
 * Shared kernel: identifiers, error types and paging primitives used by every module.
 * Contains no business logic and depends on no other module.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN, displayName = "Shared kernel")
package rw.ragis.shared;

import org.springframework.modulith.ApplicationModule;
