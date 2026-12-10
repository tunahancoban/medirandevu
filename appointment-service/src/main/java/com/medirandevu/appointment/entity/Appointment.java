package com.medirandevu.appointment.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * A booked time slot between a patient and a doctor.
 *
 * <p>Patient and doctor live in other services' databases (auth_db, doctor_db), so they are
 * kept as plain ids instead of {@code @ManyToOne} relations: there is no entity to join to here.
 * Overlapping active appointments are prevented by the EXCLUDE constraints in V1__create_appointments.sql.
 */
@Entity
@Table(name = "appointments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Appointment {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // auth-service user id of the patient (X-User-Id from the gateway)
    @Column(name = "patient_id", nullable = false, updatable = false)
    private Long patientId;

    // doctor-service doctors.id
    @Column(name = "doctor_id", nullable = false, updatable = false)
    private Long doctorId;

    // auth-service user id of the doctor, from slot validation; matches X-User-Id of the logged-in doctor
    @Column(name = "doctor_user_id", nullable = false, updatable = false)
    private Long doctorUserId;

    // Local time (Europe/Istanbul), the same clock doctor-service builds slots with
    @Column(name = "start_time", nullable = false, updatable = false)
    private LocalDateTime startTime;

    // Taken from doctor-service's slot validation, never from the client
    @Column(name = "end_time", nullable = false, updatable = false)
    private LocalDateTime endTime;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentStatus status = AppointmentStatus.BOOKED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Set together with status = CANCELLED (see chk_appointment_cancelled)
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    // Set together with cancelledAt; NULL for rows cancelled before V3
    @Enumerated(EnumType.STRING)
    @Column(name = "cancelled_by", length = 10)
    private CancelledBy cancelledBy;

    /** Cancels this appointment; the caller checks that it is still BOOKED and in the future. */
    public void cancel(LocalDateTime now, CancelledBy by) {
        this.status = AppointmentStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelledBy = by;
    }
}
