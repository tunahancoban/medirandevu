package com.medirandevu.appointment.controller;

import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    // final: @RequiredArgsConstructor only injects final fields
    private final AppointmentService appointmentService;

    // The patient id always comes from the gateway identity, never from the request body
    @PostMapping
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<AppointmentResponse> createAppointment(
            @Valid @RequestBody CreateAppointmentRequest request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(appointmentService.book(currentUserId(authentication), request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<List<AppointmentResponse>> getMyAppointments(Authentication authentication) {
        return ResponseEntity.ok(appointmentService.getMyAppointments(currentUserId(authentication)));
    }

    // Patients may cancel only their own appointments; admins any (checked in the service)
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('PATIENT', 'ADMIN')")
    public ResponseEntity<AppointmentResponse> cancelAppointment(@PathVariable Long id,
                                                                 Authentication authentication) {
        return ResponseEntity.ok(
                appointmentService.cancel(id, currentUserId(authentication), isAdmin(authentication)));
    }

    // The logged-in doctor's appointments: one day with ?date=2026-12-08, otherwise upcoming active ones
    @GetMapping("/doctor/me")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<List<AppointmentResponse>> getMyDoctorAppointments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Authentication authentication) {
        return ResponseEntity.ok(appointmentService.getDoctorAppointments(currentUserId(authentication), date));
    }

    // Public (allowed in SecurityConfig): free slots of a doctor on one day,
    // e.g. /api/appointments/availability?doctorId=1&date=2026-12-07
    @GetMapping("/availability")
    public ResponseEntity<List<AvailableSlotResponse>> getAvailability(
            @RequestParam Long doctorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(appointmentService.getAvailability(doctorId, date));
    }

    // GatewayHeaderAuthFilter sets the principal name to X-User-Id
    private Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
