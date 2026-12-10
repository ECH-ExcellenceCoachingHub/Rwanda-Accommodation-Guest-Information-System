package rw.ragis.guest.internal.domain;

/**
 * Current verification state of a guest record. Only {@link #VERIFIED} means an identity service
 * confirmed the details; details entered from a presented document remain {@link #UNVERIFIED}.
 */
public enum VerificationStatus { UNVERIFIED, VERIFIED, MISMATCH, NOT_FOUND }
