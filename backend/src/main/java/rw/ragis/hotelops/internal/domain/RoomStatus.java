package rw.ragis.hotelops.internal.domain;

/** AVAILABLE rooms can receive guests; RETIRED rooms no longer count towards the inventory. */
public enum RoomStatus { AVAILABLE, OUT_OF_SERVICE, RETIRED }
