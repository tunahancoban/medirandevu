package com.medirandevu.appointment.repository;

import com.medirandevu.appointment.entity.Appointment;
import com.medirandevu.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long>,
        JpaSpecificationExecutor<Appointment> {

    // GET /me: the patient's appointments, newest first
    List<Appointment> findAllByPatientIdOrderByStartTimeDesc(Long patientId);

    // Appointments of a doctor starting in [from, to); used for one day's availability
    List<Appointment> findAllByDoctorIdAndStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan(
            Long doctorId, AppointmentStatus status, LocalDateTime from, LocalDateTime to);

    // GET /doctor/me?date=...: everything on one day, cancelled included, in time order
    List<Appointment> findAllByDoctorUserIdAndStartTimeGreaterThanEqualAndStartTimeLessThanOrderByStartTimeAsc(
            Long doctorUserId, LocalDateTime from, LocalDateTime to);

    // GET /doctor/me without a date: active appointments from now on, in time order
    List<Appointment> findAllByDoctorUserIdAndStatusAndStartTimeGreaterThanEqualOrderByStartTimeAsc(
            Long doctorUserId, AppointmentStatus status, LocalDateTime from);
}
