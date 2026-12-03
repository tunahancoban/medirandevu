package com.medirandevu.appointment.services.interfaces;

import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.entity.Appointment;

import java.time.LocalDate;
import java.util.List;

public interface AppointmentService {
    AppointmentResponse book(Long patientId, CreateAppointmentRequest request);
    List<AppointmentResponse> getMyAppointments(Long patientId);
    AppointmentResponse cancel(Long id, Long userId, boolean isAdmin);
    List<AvailableSlotResponse> getAvailability(Long doctorId, LocalDate date);
    // date == null: upcoming active appointments; otherwise all appointments of that day
    List<AppointmentResponse> getDoctorAppointments(Long doctorUserId, LocalDate date);

}
