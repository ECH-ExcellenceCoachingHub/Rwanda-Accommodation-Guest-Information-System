package rw.ragis.reporting.internal.app;

/**
 * The figures of a daily report (master prompt section 9), in one fixed order. All are counts
 * derived from stay and guest records; none identifies a guest.
 */
public record Figures(int newRegistrations, int checkIns, int checkOuts, int activeStays, int occupiedRooms,
                      int availableRooms, int roomNights, int cancelledStays, int corrections,
                      int outstandingVerifications) {

    public static final String[] NAMES = {"newRegistrations", "checkIns", "checkOuts", "activeStays", "occupiedRooms",
            "availableRooms", "roomNights", "cancelledStays", "corrections", "outstandingVerifications"};

    public int[] toArray() {
        return new int[] {newRegistrations, checkIns, checkOuts, activeStays, occupiedRooms, availableRooms, roomNights,
                cancelledStays, corrections, outstandingVerifications};
    }

    public static Figures of(int[] v) {
        return new Figures(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9]);
    }
}
