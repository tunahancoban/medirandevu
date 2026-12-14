package com.medirandevu.doctor_service.controller;

import com.medirandevu.doctor_service.dto.*;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import com.medirandevu.doctor_service.service.interfaces.ScheduleService;
import com.medirandevu.doctor_service.service.interfaces.TimeOffService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import com.medirandevu.doctor_service.exception.InvalidPageRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService doctorService;
    private final ScheduleService scheduleService;
    private final TimeOffService timeOffService;

    // Public: active doctors, paged; optionally of one department and/or matching a name,
    // e.g. /api/doctors?departmentId=2&q=yılmaz&page=0&size=12&sortBy=lastName
    @Operation(summary = "Aktif doktorları sayfalı listeler; bölüme ve isme göre filtrelenebilir.")
    @GetMapping
    public ResponseEntity<PageResponse<DoctorResponse>> getDoctors(@RequestParam(required = false) Long departmentId,
                                                                   @RequestParam(required = false) String q,
                                                                   @RequestParam(defaultValue = "0") int page,
                                                                   @RequestParam(defaultValue = "5") int size,
                                                                   @RequestParam(defaultValue = "id") String sortBy,
                                                                   @RequestParam(defaultValue = "true") boolean ascending) {
        return ResponseEntity.ok(doctorService.getAll(departmentId, q,
                pageable(page, size, sortBy, ascending)));
    }

    // Admin: every doctor, inactive ones included (the public list above shows active ones only)
    @Operation(summary = "Tüm doktorları inaktif olsa dahi sayfalı listeler")
    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<DoctorResponse>> getAllDoctors(@RequestParam(required = false) String q,
                                                                      @RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "5") int size,
                                                                      @RequestParam(defaultValue = "id") String sortBy,
                                                                      @RequestParam(defaultValue = "true") boolean ascending) {
        return ResponseEntity.ok(doctorService.getAllForAdmin(q,
                pageable(page, size, sortBy, ascending)));
    }

    @Operation(summary = "Idsine göre doktoru listeler")
    @GetMapping("/{id}")
    public ResponseEntity<DoctorResponse> getDoctorById(@PathVariable Long id) {
        return ResponseEntity.ok(doctorService.getById(id));
    }


    @GetMapping("/{id}/schedule")
    public ResponseEntity<List<ScheduleResponse>> getSchedule(@PathVariable Long id) {
        return ResponseEntity.ok(scheduleService.getSchedule(id));
    }

    // Public: free slots for one day, e.g. /api/doctors/1/slots?date=2026-11-27
    @GetMapping("/{id}/slots")
    public ResponseEntity<List<SlotResponse>> getSlots(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(scheduleService.getSlots(id, date));
    }

    // Used by appointment-service before booking, e.g. /api/doctors/1/slots/validate?start=2026-12-07T09:00
    // 404 only when the doctor does not exist; every other problem is 200 with valid=false and a reason
    @GetMapping("/{id}/slots/validate")
    public ResponseEntity<SlotValidationResponse> validateSlots(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start) {
        return ResponseEntity.ok(scheduleService.validateSlot(id,start));
    }

    // Admin only: the service does not check ownership, so a DOCTOR here could edit or
    // deactivate any other doctor's profile.
    @PostMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DoctorResponse> updateDoctor(@PathVariable Long id,
            @Valid @RequestBody UpdateDoctorRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(doctorService.update(id,request));
    }


    // Admin links an existing auth-service user to a new doctor profile
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<DoctorResponse> createDoctor(@Valid @RequestBody CreateDoctorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(doctorService.create(request));
    }
    
    // "/me" endpoints act on the doctor profile of the logged-in user
    @GetMapping("/me")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<DoctorResponse> getMe(Authentication authentication) {
        return ResponseEntity.ok(doctorService.getByUserId(currentUserId(authentication)));
    }

    @PutMapping("/me/schedule")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<List<ScheduleResponse>> updateMySchedule(
            Authentication authentication,
            @Valid @RequestBody WeeklyScheduleRequest request) {
        return ResponseEntity.ok(
                scheduleService.updateMySchedule(currentUserId(authentication), request));
    }

    @GetMapping("/me/time-off")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<List<TimeOffResponse>> getMyTimeOff(Authentication authentication){
        return ResponseEntity.ok(timeOffService.getMyTimeOff(currentUserId(authentication)));
    }

    @PostMapping("/me/time-off")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<List<TimeOffResponse>> createTimeOffDay(Authentication authentication, @RequestBody @Valid TimeOffRequest request){
        return ResponseEntity.status(HttpStatus.CREATED).body(timeOffService.addMyTimeOff(currentUserId(authentication), request));
    }

    // Opens one closed day again, e.g. DELETE /api/doctors/me/time-off/2026-12-24
    @DeleteMapping("/me/time-off/{date}")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<Void> delMyTimeOff(
            Authentication authentication,
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        timeOffService.removeMyTimeOff(currentUserId(authentication), date);
        return ResponseEntity.noContent().build();
    }

    // One page never holds more than this, whatever the client asks for
    static final int MAX_PAGE_SIZE = 50;

    // ?sortBy= values the doctor lists accept; anything else is 400 instead of a 500 from Spring Data
    private static final Map<String, String> SORTABLE = Map.of(
            "id", "id",
            "firstName", "firstName",
            "lastName", "lastName",
            "title", "title",
            "department", "department.name");

    // Shared by both doctor lists: page >= 0, size 1..MAX_PAGE_SIZE, and ties ordered by id so
    // paging never shows a doctor twice or skips one
    private static Pageable pageable(int page, int size, String sortBy, boolean ascending) {
        String property = SORTABLE.get(sortBy);
        if (property == null) {
            throw new InvalidPageRequestException("Geçersiz sıralama alanı: " + sortBy);
        }
        Sort.Direction direction = ascending ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(direction, property);
        if (!property.equals("id")) {
            sort = sort.and(Sort.by(direction, "id"));
        }
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), sort);
    }

    // The JWT subject (authentication name) holds the auth-service user id
    private Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}