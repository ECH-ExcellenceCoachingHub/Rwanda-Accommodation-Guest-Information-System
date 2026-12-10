package rw.ragis.exchange.internal.domain;

/** What an institution asks for. Each category has its own configured workflow and delivery. */
public enum RequestCategory {
    /** Stays of one person, identified by an identity document, at facilities in the approved scope. */
    GUEST_STAY_HISTORY,
    /** Stay-level records of one facility (dates, rooms, nights, nationality), without guest identity. */
    FACILITY_STAY_RECORDS
}
