package rw.ragis.accommodation.internal.domain;

/** Result of checking a business TIN against the taxpayer registry at registration time. */
public enum TinVerificationStatus {
    /** The registry returned a taxpayer record for this TIN. Not proof of accommodation licensing. */
    REGISTRY_MATCHED,
    /** The registry answered but had no record; details were entered manually and need review. */
    NOT_FOUND_IN_REGISTRY,
    /** The registry could not be reached or is not integrated; details were entered manually. */
    REGISTRY_UNAVAILABLE
}
