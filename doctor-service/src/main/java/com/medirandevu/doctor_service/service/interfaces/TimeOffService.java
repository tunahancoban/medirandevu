package com.medirandevu.doctor_service.service.interfaces;

import com.medirandevu.doctor_service.dto.TimeOffRequest;
import com.medirandevu.doctor_service.dto.TimeOffResponse;

import java.time.LocalDate;
import java.util.List;

/** Days a doctor closes for booking. Every method acts on the doctor profile of {@code userId} only. */
public interface TimeOffService {
    // Closed days from today on, in date order
    List<TimeOffResponse> getMyTimeOff(Long userId);
    // Closes every day of [from, to]; returns only the days that were not closed before
    List<TimeOffResponse> addMyTimeOff(Long userId, TimeOffRequest request);
    // Opens a closed day again; does nothing if it was not closed
    void removeMyTimeOff(Long userId, LocalDate date);
}
