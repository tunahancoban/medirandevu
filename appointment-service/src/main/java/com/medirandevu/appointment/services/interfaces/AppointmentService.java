package com.medirandevu.appointment.services.interfaces;

import com.medirandevu.appointment.dto.AppointmentResponse;
import com.medirandevu.appointment.dto.AppointmentSearch;
import com.medirandevu.appointment.entity.CancelledBy;
import com.medirandevu.appointment.dto.AvailableSlotResponse;
import com.medirandevu.appointment.dto.CreateAppointmentRequest;
import com.medirandevu.appointment.entity.Appointment;

import java.time.LocalDate;
import java.util.List;

public interface AppointmentService {
    AppointmentResponse book(Long patientId, CreateAppointmentRequest request);
    List<AppointmentResponse> getMyAppointments(Long patientId);
    // by = the caller's role: a patient may cancel own bookings, a doctor the bookings with them, an admin any
    AppointmentResponse cancel(Long id, Long userId, CancelledBy by);
    List<AvailableSlotResponse> getAvailability(Long doctorId, LocalDate date);
    // date == null: upcoming active appointments; otherwise all appointments of that day
    List<AppointmentResponse> getDoctorAppointments(Long doctorUserId, LocalDate date);
    // Admin: every appointment matching the filters, in time order
    List<AppointmentResponse> search(AppointmentSearch search);

}
