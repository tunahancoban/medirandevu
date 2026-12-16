package com.medirandevu.doctor_service.exception;

public class InvalidDoctorAccountException extends RuntimeException {
    public InvalidDoctorAccountException(String message) {
        super(message);
    }
}
