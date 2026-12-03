package com.medirandevu.appointment.client;

import com.medirandevu.appointment.dto.AvailableSlotResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * doctor-service API, called directly (base URL: spring.http.serviceclient.doctor.base-url).
 * The @DateTimeFormat annotations are required: without them the client formats dates in a short
 * locale style (e.g. 12/7/26), which doctor-service rejects with 400.
 */
@HttpExchange("/api/doctors")
public interface DoctorClient {

    // 200 with valid=true/false and a reason; 404 only if the doctor does not exist
    @GetExchange("/{id}/slots/validate")
    SlotValidationResponse validateSlot(@PathVariable("id") Long doctorId,
                                        @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start);

    // Slots of one day from the doctor's weekly schedule (booked ones included); 404 if unknown or inactive
    @GetExchange("/{id}/slots")
    List<AvailableSlotResponse> getSlots(@PathVariable("id") Long doctorId,
                                         @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date);
}
