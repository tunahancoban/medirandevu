package com.medirandevu.patient.controller;

import com.medirandevu.patient.dto.CreatePatientProfileRequest;
import com.medirandevu.patient.dto.PageResponse;
import com.medirandevu.patient.dto.PatientResponse;
import com.medirandevu.patient.dto.UpdatePatientProfileRequest;
import com.medirandevu.patient.exception.InvalidPageRequestException;
import com.medirandevu.patient.entity.Patient;
import com.medirandevu.patient.services.PatientService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/patients")
@RequiredArgsConstructor
public class PatientController {
    private final PatientService patientService;

    @Operation(summary = "Hasta profili oluşturma işlemi yapar",
            description = "Hasta isim, soyisim, telefon numarası, kan tipi, cinsiyet ve doğum tarihiyle hasta profili oluşturabilirsin.")
    @PostMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientResponse> createProfile(Authentication authentication ,@Valid @RequestBody CreatePatientProfileRequest request){
        return ResponseEntity.status(HttpStatus.CREATED).body(patientService.createProfile(currentUserId(authentication), request));
    }

    @Operation(summary = "Hasta profilini görebilirsin.",
            description = "Hasta isim, soyisim, telefon numarası, kan tipi, cinsiyet ve doğum tarihiyle hasta profilini görebilirsin.")
    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientResponse> getProfile(Authentication authentication){
        return ResponseEntity.ok(patientService.getProfile(currentUserId(authentication)));
    }


    @Operation(summary = "Hasta profilini güncelleyebilirsin.",
            description = "Hasta isim, soyisim, telefon numarası, kan tipi, cinsiyet ve doğum tarihiyle hasta profilini güncelleyebilirsin.")
    @PutMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<PatientResponse> updateProfile(Authentication authentication ,@Valid @RequestBody UpdatePatientProfileRequest request){
        return ResponseEntity.ok(patientService.updateProfile(currentUserId(authentication), request));
    }


    @Operation(summary = "Hasta profilini idye göre döndürür.",
            description = "Hasta bilgilerini idye göre geri döndürme işlemi yapar")
    @GetMapping("/{id:\\d+}")
    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
    public ResponseEntity<PatientResponse> getById(@PathVariable Long id){
        return ResponseEntity.ok(patientService.getById(id));
    }

    // Appointments store the patient's auth user id; this turns it into the profile (name etc.)
    @GetMapping("/by-user/{userId}")
    @PreAuthorize("hasAnyRole('DOCTOR', 'ADMIN')")
    public ResponseEntity<PatientResponse> getByUserId(@PathVariable Long userId){
        return ResponseEntity.ok(patientService.getByUserId(userId));
    }

    // Admin: one page of patients matching the name or phone (no q: all patients),
    // e.g. /api/patients?q=yılmaz&page=0&size=20&sortBy=lastName
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PageResponse<PatientResponse>> search(@RequestParam(required = false) String q,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "5") int size,
                                                        @RequestParam(defaultValue = "id") String sortBy,
                                                        @RequestParam(defaultValue = "true") boolean ascending){

        return ResponseEntity.ok(patientService.search(q, pageable(page, size, sortBy, ascending)));
    }

    @PutMapping("/{id:\\d+}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PatientResponse> updateById(@PathVariable Long id,
                                                      @Valid @RequestBody UpdatePatientProfileRequest request){
        return ResponseEntity.ok(patientService.updateById(id, request));
    }

    // One page never holds more than this, whatever the client asks for
    static final int MAX_PAGE_SIZE = 50;

    // ?sortBy= values the patient list accepts (fields of Patient); anything else is 400 instead of a 500 from Spring Data
    private static final Map<String, String> SORTABLE = Map.of(
            "id", "id",
            "firstName", "firstName",
            "lastName", "lastName",
            "birthDate", "birthDate");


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

    private Long currentUserId(Authentication authentication) {
        return Long.valueOf(authentication.getName());
    }
}
