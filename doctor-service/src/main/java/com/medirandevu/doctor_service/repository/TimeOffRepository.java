package com.medirandevu.doctor_service.repository;

import com.medirandevu.doctor_service.entity.TimeOff;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface TimeOffRepository extends JpaRepository<TimeOff, Long> {

    // Slot generation and validation: is the doctor off on this day?
    boolean existsByDoctorIdAndOffDate(Long doctorId, LocalDate offDate);

    // Closed days from a date on (today, for the doctor's own list)
    List<TimeOff> findAllByDoctorIdAndOffDateGreaterThanEqualOrderByOffDateAsc(Long doctorId, LocalDate from);

    // Closed days already in a range, so adding a range skips them
    List<TimeOff> findAllByDoctorIdAndOffDateBetween(Long doctorId, LocalDate from, LocalDate to);

    // Returns how many rows were deleted (0 when the day was not closed)
    long deleteByDoctorIdAndOffDate(Long doctorId, LocalDate offDate);
}
