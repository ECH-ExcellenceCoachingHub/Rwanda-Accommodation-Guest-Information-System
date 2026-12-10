/**
 * Guest identity: one protected record per identity document, linked to the facilities that
 * registered the guest, with verification against the national identity services.
 *
 * <p>Hotel staff see only guests linked to a facility they currently work at. Institutional access
 * (RNP, RRA) to guest data is not provided by this module; it will go through the approval-based
 * information-exchange workflow.
 */
@ApplicationModule(displayName = "Guest identity")
package rw.ragis.guest;

import org.springframework.modulith.ApplicationModule;
