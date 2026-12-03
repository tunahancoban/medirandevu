package com.medirandevu.appointment.client;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

import java.time.LocalDateTime;

@HttpExchange("/api/doctors")
public interface DoctorClient {

    @GetExchange("/{id}/slots/validate")
    SlotValidationResponse validateSlot(
            @PathVariable("id") Long doctorId,
            @RequestParam("start") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)LocalDateTime start);



}
