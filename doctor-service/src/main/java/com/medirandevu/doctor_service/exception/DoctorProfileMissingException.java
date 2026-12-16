package com.medirandevu.doctor_service.exception;

import com.medirandevu.common.error.ResourceNotFoundException;

/**
 * The caller is logged in as a doctor but has no doctor profile: auth-service and doctor-service
 * disagree. Still a 404 for the client, but logged as WARN since it points to inconsistent data,
 * not to a bad request.
 *
 * <p>Extends {@link ResourceNotFoundException} so callers that catch the general case keep working.
 */
public class DoctorProfileMissingException extends ResourceNotFoundException {
    public DoctorProfileMissingException() {
        super("Bu hesaba bağlı doktor profili yok");
    }
}
