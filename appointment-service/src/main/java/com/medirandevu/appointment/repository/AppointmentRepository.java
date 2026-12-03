package com.medirandevu.appointment.repository;

import com.medirandevu.appointment.entity.Appointment;
import com.medirandevu.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    // GET /me: the patient's appointments, newest first
    List<Appointment> findAllByPatientIdOrderByStartTimeDesc(Long patientId);

    // Appointments of a doctor starting in [from, to); used for one day's availability
    List<Appointment> findAllByDoctorIdAndStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(
            Long doctorId, AppointmentStatus status, LocalDateTime from, LocalDateTime to);
}
