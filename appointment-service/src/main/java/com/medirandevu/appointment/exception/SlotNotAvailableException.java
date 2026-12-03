package com.medirandevu.appointment.exception;

/**
 * 422 – doctor-service answered valid=false: the time is not a bookable slot of this doctor
 * (inactive doctor, day off, lunch break, off the slot grid, already started...).
 * The message is doctor-service's {@code reason}.
 */
public class SlotNotAvailableException extends RuntimeException {
    public SlotNotAvailableException(String reason) { super(reason); }
}
