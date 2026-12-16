package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.doctor_service.dto.TimeOffRequest;
import com.medirandevu.doctor_service.dto.TimeOffResponse;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.entity.TimeOff;
import com.medirandevu.doctor_service.exception.DoctorInactiveException;
import com.medirandevu.doctor_service.exception.DoctorProfileMissingException;
import com.medirandevu.doctor_service.exception.InvalidTimeOffException;
import com.medirandevu.doctor_service.exception.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.repository.TimeOffRepository;
import com.medirandevu.doctor_service.service.interfaces.TimeOffService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Days a doctor closes for booking. ScheduleServiceImpl offers no slots on them, so neither the
 * public slot list nor appointment-service's booking check accepts those days.
 *
 * <p>Existing appointments on a closed day are not touched here: doctor-service does not know
 * them. The frontend warns the doctor and lets them cancel those appointments.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TimeOffServiceImpl implements TimeOffService {

    // One request may close at most this many days (a long leave is still one request)
    static final int MAX_DAYS = 90;

    private final TimeOffRepository timeOffRepository;
    private final DoctorRepository doctorRepository;
    private final Clock clock;

    @Override
    public List<TimeOffResponse> getMyTimeOff(Long userId) {
        Doctor doctor = findDoctor(userId);
        return timeOffRepository
                .findAllByDoctorIdAndOffDateGreaterThanEqualOrderByOffDateAsc(doctor.getId(), LocalDate.now(clock))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public List<TimeOffResponse> addMyTimeOff(Long userId, TimeOffRequest request) {
        Doctor doctor = findDoctor(userId);
        // Same rule as the weekly schedule: an inactive doctor cannot change availability
        if (!doctor.isActive()) {
            throw new DoctorInactiveException("Doktor aktif değil: " + doctor.getId());
        }

        LocalDate from = request.from();
        LocalDate to = request.to() != null ? request.to() : from;
        validateRange(from, to);

        // Days already closed are skipped, so sending the same range twice is harmless
        Set<LocalDate> alreadyClosed = timeOffRepository
                .findAllByDoctorIdAndOffDateBetween(doctor.getId(), from, to).stream()
                .map(TimeOff::getOffDate)
                .collect(Collectors.toSet());

        String reason = normalizeReason(request.reason());
        List<TimeOff> newDays = from.datesUntil(to.plusDays(1))
                .filter(day -> !alreadyClosed.contains(day))
                .map(day -> TimeOff.builder().doctor(doctor).offDate(day).reason(reason).build())
                .toList();

        // A concurrent request closing the same day hits uq_time_off_doctor_date → 409 via the handler
        return timeOffRepository.saveAll(newDays).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void removeMyTimeOff(Long userId, LocalDate date) {
        // Idempotent: opening a day that is not closed is not an error
        timeOffRepository.deleteByDoctorIdAndOffDate(findDoctor(userId).getId(), date);
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from.isBefore(LocalDate.now(clock))) {
            throw new InvalidTimeOffException("Geçmiş bir tarih kapatılamaz");
        }
        if (to.isBefore(from)) {
            throw new InvalidTimeOffException("Bitiş tarihi başlangıçtan önce olamaz");
        }
        // +1: both ends are included, so from == to is one day
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new InvalidTimeOffException("Tek seferde en fazla " + MAX_DAYS + " gün kapatılabilir");
        }
    }

    private static String normalizeReason(String reason) {
        return (reason == null || reason.isBlank()) ? null : reason.trim();
    }

    private Doctor findDoctor(Long userId) {
        return doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new DoctorProfileMissingException());
    }

    private TimeOffResponse toResponse(TimeOff timeOff) {
        return new TimeOffResponse(timeOff.getOffDate(), timeOff.getReason());
    }
}
