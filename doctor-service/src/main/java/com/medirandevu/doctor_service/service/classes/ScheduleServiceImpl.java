package com.medirandevu.doctor_service.service.classes;

import com.medirandevu.doctor_service.dto.*;
import com.medirandevu.doctor_service.entity.Doctor;
import com.medirandevu.doctor_service.entity.Schedule;
import com.medirandevu.doctor_service.exception.DoctorInactiveException;
import com.medirandevu.doctor_service.exception.DoctorProfileMissingException;
import com.medirandevu.doctor_service.exception.InvalidScheduleException;
import com.medirandevu.doctor_service.exception.ResourceNotFoundException;
import com.medirandevu.doctor_service.repository.DoctorRepository;
import com.medirandevu.doctor_service.repository.ScheduleRepository;
import com.medirandevu.doctor_service.repository.TimeOffRepository;
import com.medirandevu.doctor_service.service.interfaces.ScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ScheduleServiceImpl implements ScheduleService {

    private final ScheduleRepository scheduleRepository;
    private final DoctorRepository doctorRepository;
    private final TimeOffRepository timeOffRepository;
    private final Clock clock;

    @Override
    public List<ScheduleResponse> getSchedule(Long doctorId) {
        ensureDoctorExists(doctorId);
        return scheduleRepository.findAllByDoctorId(doctorId).stream()
                .sorted(Comparator.comparing(Schedule::getDayOfWeek))
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public List<ScheduleResponse> updateMySchedule(Long userId, WeeklyScheduleRequest request) {
        Doctor doctor = doctorRepository.findByUserId(userId)
                .orElseThrow(() -> new DoctorProfileMissingException());
        // Inactive doctors cannot change their working hours
        if (!doctor.isActive()) {
            throw new DoctorInactiveException("Doktor aktif değil: " + doctor.getId());
        }

        validate(request.days());

        // Full replace: drop the old week, then insert the new days
        scheduleRepository.deleteAllByDoctorId(doctor.getId());

        List<Schedule> schedules = request.days().stream()
                .map(day -> Schedule.builder()
                        .doctor(doctor)
                        .dayOfWeek(day.dayOfWeek())
                        .startTime(day.startTime())
                        .endTime(day.endTime())
                        .slotMinutes(day.slotMinutes())
                        .breakStart(day.breakStart())
                        .breakEnd(day.breakEnd())
                        .build())
                .toList();

        return scheduleRepository.saveAll(schedules).stream()
                .sorted(Comparator.comparing(Schedule::getDayOfWeek))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public List<SlotResponse> getSlots(Long doctorId, LocalDate date) {
        ensureDoctorExists(doctorId);
        ensureDoctorIsActive(doctorId);
        return freeSlots(doctorId, date);
    }

    // Unknown doctor is still 404; an inactive doctor is a normal "no" so the caller can show the reason
    @Override
    public SlotValidationResponse validateSlot(Long doctorId, LocalDateTime start) {
        // One query gives existence, active flag and the user id that goes into the answer
        Doctor doctor = doctorRepository.findById(doctorId)
                .orElseThrow(() -> new ResourceNotFoundException("Doktor bulunamadı: " + doctorId));
        if (!doctor.isActive()) {
            return SlotValidationResponse.invalid(start, "Doktor aktif değil");
        }
        // Checked here too (not only in freeSlots) to give the patient the real reason
        if (timeOffRepository.existsByDoctorIdAndOffDate(doctorId, start.toLocalDate())) {
            return SlotValidationResponse.invalid(start, "Doktor bu tarihte çalışmıyor");
        }
        return slotsFromSchedule(doctorId, start.toLocalDate()).stream()
                .filter(slot -> slot.start().equals(start))
                .findFirst()
                .map(slot -> SlotValidationResponse.ok(slot.start(), slot.end(), doctor.getUserId()))
                .orElseGet(() -> SlotValidationResponse.invalid(start, "Bu saatte başlayan uygun bir slot yok"));
    }

    // Slots of one day: none on a day the doctor closed, otherwise from the weekly schedule.
    // Callers check the doctor first.
    private List<SlotResponse> freeSlots(Long doctorId, LocalDate date) {
        if (timeOffRepository.existsByDoctorIdAndOffDate(doctorId, date)) {
            return List.of();                                  // doctor closed this day
        }
        return slotsFromSchedule(doctorId, date);
    }

    // Slots of one day from the weekly schedule only (closed days are handled by the callers)
    private List<SlotResponse> slotsFromSchedule(Long doctorId, LocalDate date) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (date.isBefore(now.toLocalDate())) {
            return List.of();                                  // past day → no slots
        }

        return scheduleRepository.findByDoctorIdAndDayOfWeek(doctorId, date.getDayOfWeek())
                .map(schedule -> buildSlots(schedule, date, now))
                .orElse(List.of());                            // doctor doesn't work that day
    }

    // Working hours minus the lunch break: one period, or two (before and after the break)
    private List<SlotResponse> buildSlots(Schedule schedule, LocalDate date, LocalDateTime now) {
        List<SlotResponse> slots = new ArrayList<>();
        if (schedule.getBreakStart() == null) {
            addSlots(slots, date.atTime(schedule.getStartTime()), date.atTime(schedule.getEndTime()),
                    schedule.getSlotMinutes(), now);
        } else {
            // The afternoon is split on its own, so its first slot starts exactly when the break ends
            addSlots(slots, date.atTime(schedule.getStartTime()), date.atTime(schedule.getBreakStart()),
                    schedule.getSlotMinutes(), now);
            addSlots(slots, date.atTime(schedule.getBreakEnd()), date.atTime(schedule.getEndTime()),
                    schedule.getSlotMinutes(), now);
        }
        return slots;
    }

    // Splits one period into fixed-length slots; a leftover shorter than one slot is dropped
    private void addSlots(List<SlotResponse> slots, LocalDateTime from, LocalDateTime to,
                          int slotMinutes, LocalDateTime now) {
        LocalDateTime cursor = from;
        while (!cursor.plusMinutes(slotMinutes).isAfter(to)) {
            LocalDateTime slotEnd = cursor.plusMinutes(slotMinutes);
            if (cursor.isAfter(now)) {                         // skip slots that already started
                slots.add(new SlotResponse(cursor, slotEnd));
            }
            cursor = slotEnd;
        }
    }

    // Business rules that @Valid can't express: unique days, end after start, a valid break,
    // room for at least one slot
    private void validate(List<ScheduleRequest> days) {
        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (ScheduleRequest day : days) {
            if (!seen.add(day.dayOfWeek())) {
                throw new InvalidScheduleException(day.dayOfWeek() + " günü birden fazla kez gönderildi");
            }
            if (!day.endTime().isAfter(day.startTime())) {
                throw new InvalidScheduleException(day.dayOfWeek() + ": bitiş saati başlangıçtan sonra olmalı");
            }
            if ((day.breakStart() == null) != (day.breakEnd() == null)) {
                throw new InvalidScheduleException(day.dayOfWeek() + ": mola başlangıç ve bitişi birlikte gönderilmeli");
            }
            if (day.breakStart() == null) {
                if (minutes(day.startTime(), day.endTime()) < day.slotMinutes()) {
                    throw new InvalidScheduleException(day.dayOfWeek() + ": çalışma süresi en az bir slot kadar olmalı");
                }
                continue;
            }
            if (!day.breakStart().isAfter(day.startTime()) || !day.breakEnd().isBefore(day.endTime())) {
                throw new InvalidScheduleException(day.dayOfWeek() + ": mola çalışma saatlerinin içinde olmalı");
            }
            if (!day.breakEnd().isAfter(day.breakStart())) {
                throw new InvalidScheduleException(day.dayOfWeek() + ": mola bitişi başlangıcından sonra olmalı");
            }
            if (minutes(day.startTime(), day.breakStart()) < day.slotMinutes()
                    && minutes(day.breakEnd(), day.endTime()) < day.slotMinutes()) {
                throw new InvalidScheduleException(day.dayOfWeek() + ": moladan önce veya sonra en az bir slot sığmalı");
            }
        }
    }

    private static long minutes(LocalTime from, LocalTime to) {
        return Duration.between(from, to).toMinutes();
    }

    private void ensureDoctorExists(Long doctorId) {
        if (!doctorRepository.existsById(doctorId)) {
            throw new ResourceNotFoundException("Doktor bulunamadı: " + doctorId);
        }
    }

    private void ensureDoctorIsActive(Long doctorId){
        if (!doctorRepository.existsByIdAndActiveTrue(doctorId)) {
            throw new DoctorInactiveException("Doktor aktif değil: " + doctorId);
        }
    }

    private ScheduleResponse toResponse(Schedule s) {
        return new ScheduleResponse(s.getDayOfWeek(), s.getStartTime(), s.getEndTime(), s.getSlotMinutes(),
                s.getBreakStart(), s.getBreakEnd());
    }
}