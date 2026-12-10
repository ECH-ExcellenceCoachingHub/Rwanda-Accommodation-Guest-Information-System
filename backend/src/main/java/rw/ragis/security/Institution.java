package rw.ragis.security;

/** Organisation a user acts for. Carried in the {@code institution} token claim (admin-managed). */
public enum Institution {
    HOTEL,
    RNP,
    RRA,
    PLATFORM
}
