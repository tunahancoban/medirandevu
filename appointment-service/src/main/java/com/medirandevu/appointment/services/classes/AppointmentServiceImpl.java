package com.medirandevu.appointment.services.classes;

import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.appointment.client.DoctorClient;
import com.medirandevu.appointment.client.SlotValidationResponse;
import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AppointmentSearch;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.entity.Appointment;
import com.medirandevu.appointment.entity.AppointmentStatus;
import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.exception.*;
import com.medirandevu.appointment.repository.AppointmentRepository;
import com.medirandevu.appointment.services.interfaces.AppointmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * No class-level @Transactional on purpose: book() calls doctor-service over HTTP and then does a
 * single INSERT, so a transaction would only hold a DB connection open during the remote call.
 * Only cancel() needs one (load, change, flush on commit).
 */
@Service
@RequiredArgsConstructor
public class AppointmentServiceImpl implements AppointmentService {

    // Admin search: without dates it shows the next 30 days; one request covers at most ~3 months
    static final int DEFAULT_SEARCH_DAYS = 30;
    static final int MAX_SEARCH_DAYS = 92;


    private final AppointmentRepository appointmentRepository;
    private final DoctorClient doctorClient;
    private final Clock clock;

    @Override
    public AppointmentResponse book(Long patientId, CreateAppointmentRequest request) {
        // 1) doctor-service decides whether this time is a real slot of the doctor
        SlotValidationResponse slot = callDoctorService(
                () -> doctorClient.validateSlot(request.doctorId(), request.start()));
        if (!slot.valid()) {
            throw new SlotNotAvailableException(slot.reason());
        }
        if (slot.doctorUserId() == null) {
            // doctor-service is older than this contract; without it the doctor could never see the booking
            throw new IllegalStateException("doctor-service did not return doctorUserId for doctor " + request.doctorId());
        }

        // 2) Times come from doctor-service, never from the client
        Appointment appointment = Appointment.builder()
                .patientId(patientId)
                .doctorId(request.doctorId())
                .doctorUserId(slot.doctorUserId())
                .startTime(slot.start())
                .endTime(slot.end())
                .status(AppointmentStatus.BOOKED)
                .createdAt(LocalDateTime.now(clock))
                .build();

        // 3) The EXCLUDE constraints are the real guard against double booking: checking first and
        //    inserting after would let two concurrent requests both see the slot as free.
        try {
            return toResponse(appointmentRepository.saveAndFlush(appointment));
        } catch (DataIntegrityViolationException e) {
            SlotAlreadyBookedException booked = SlotAlreadyBookedException.from(e);
            throw booked != null ? booked : e;
        }
    }

    @Override
    public List<AppointmentResponse> getMyAppointments(Long patientId) {
        return appointmentRepository.findAllByPatientIdOrderByStartTimeDesc(patientId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public AppointmentResponse cancel(Long id, Long userId, CancelledBy by) {
        // An appointment the caller may not touch is reported as missing, so other people's ids don't leak
        Appointment appointment = appointmentRepository.findById(id)
                .filter(a -> mayCancel(a, userId, by))
                .orElseThrow(() -> new ResourceNotFoundException("Randevu bulunamadı: " + id));

        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new AppointmentNotCancellableException("Randevu zaten iptal edilmiş");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (!appointment.getStartTime().isAfter(now)) {
            throw new AppointmentNotCancellableException("Başlamış veya geçmiş randevu iptal edilemez");
        }

        appointment.cancel(now, by);   // saved by dirty checking when the transaction commits
        return toResponse(appointment);
    }

    @Override
    public List<AvailableSlotResponse> getAvailability(Long doctorId, LocalDate date) {
        List<AvailableSlotResponse> slots = callDoctorService(() -> doctorClient.getSlots(doctorId, date));
        if (slots.isEmpty()) {
            return slots;
        }

        List<Appointment> booked = appointmentRepository
                .findAllByDoctorIdAndStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(
                        doctorId, AppointmentStatus.BOOKED, date.atStartOfDay(), date.plusDays(1).atStartOfDay());

        // Drop every slot that overlaps a booking (not only equal starts), matching the DB constraint
        return slots.stream()
                .filter(slot -> booked.stream().noneMatch(a -> overlaps(slot, a)))
                .toList();
    }

    @Override
    public List<AppointmentResponse> getDoctorAppointments(Long doctorUserId, LocalDate date) {
        List<Appointment> appointments = (date == null)
                ? appointmentRepository.findAllByDoctorUserIdAndStatusAndStartTimeGreaterThanEqualOrderByStartTimeAsc(
                        doctorUserId, AppointmentStatus.BOOKED, LocalDateTime.now(clock))
                : appointmentRepository.findAllByDoctorUserIdAndStartTimeGreaterThanEqualAndStartTimeLessThanOrderByStartTimeAsc(
                        doctorUserId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        return appointments.stream().map(this::toResponse).toList();
    }

    @Override
    public List<AppointmentResponse> search(AppointmentSearch search) {
        LocalDate from = search.from() != null ? search.from() : LocalDate.now(clock);
        LocalDate to = search.to() != null ? search.to() : from.plusDays(DEFAULT_SEARCH_DAYS);
        if (to.isBefore(from)) {
            throw new InvalidDateRangeException("Bitiş tarihi başlangıçtan önce olamaz");
        }
        if (ChronoUnit.DAYS.between(from, to) > MAX_SEARCH_DAYS) {
            throw new InvalidDateRangeException("Tarih aralığı en fazla " + MAX_SEARCH_DAYS + " gün olabilir");
        }

        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> filters = new ArrayList<>();
            filters.add(cb.greaterThanOrEqualTo(root.get("startTime"), from.atStartOfDay()));
            filters.add(cb.lessThan(root.get("startTime"), to.plusDays(1).atStartOfDay()));
            if (search.doctorId() != null) filters.add(cb.equal(root.get("doctorId"), search.doctorId()));
            if (search.patientId() != null) filters.add(cb.equal(root.get("patientId"), search.patientId()));
            if (search.status() != null) filters.add(cb.equal(root.get("status"), search.status()));
            return cb.and(filters.toArray(Predicate[]::new));
        };
        return appointmentRepository.findAll(spec, Sort.by("startTime", "id")).stream()
                .map(this::toResponse)
                .toList();
    }

    private static boolean mayCancel(Appointment a, Long userId, CancelledBy by) {
        return switch (by) {
            case ADMIN -> true;
            case PATIENT -> a.getPatientId().equals(userId);
            // doctorUserId is the doctor's auth user id, the same id the gateway sends as X-User-Id
            case DOCTOR -> a.getDoctorUserId().equals(userId);
        };
    }

    // [slot.start, slot.end) and [a.start, a.end) share at least one moment
    private static boolean overlaps(AvailableSlotResponse slot, Appointment a) {
        return slot.start().isBefore(a.getEndTime()) && a.getStartTime().isBefore(slot.end());
    }

    /**
     * Runs a doctor-service call and turns HTTP client errors into this service's exceptions:
     * 404 → doctor not found, 409 → doctor inactive, connection problems / timeouts / 5xx → 503.
     * Other 4xx are left as they are: they mean a bug in this client, so they surface as 500.
     */
    private <T> T callDoctorService(Supplier<T> call) {
        try {
            return call.get();
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResourceNotFoundException("Doktor bulunamadı");
        } catch (HttpClientErrorException.Conflict e) {
            // Only getSlots answers 409 (inactive doctor); validateSlot reports it as valid=false instead
            throw new DoctorInactiveException();
        } catch (ResourceAccessException | HttpServerErrorException e) {
            throw new DoctorServiceUnavailableException(e);
        }
    }

    private AppointmentResponse toResponse(Appointment a) {
        return new AppointmentResponse(a.getId(), a.getDoctorId(), a.getPatientId(),
                a.getStartTime(), a.getEndTime(), a.getStatus(), a.getCancelledBy());
    }
}
