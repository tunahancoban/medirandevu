package com.medirandevu.auth.kafka;

import com.medirandevu.auth.service.interfaces.AuthService;
import com.medirandevu.common.event.DoctorProfileCreatedEvent;
import com.medirandevu.common.event.DoctorProfileRejectedEvent;
import com.medirandevu.common.event.Topics;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Replies from doctor-service to a DoctorAccountCreatedEvent. Both handlers are idempotent,
 * so a message delivered twice changes nothing the second time.
 */
@Component
@RequiredArgsConstructor
public class DoctorProfileListener {

    private final AuthService authService;
    private final JsonMapper jsonMapper;

    @KafkaListener(topics = Topics.DOCTOR_PROFILE_CREATED)
    public void onProfileCreated(String payload) {
        DoctorProfileCreatedEvent event = jsonMapper.readValue(payload, DoctorProfileCreatedEvent.class);
        authService.activateDoctor(event.userId());
    }

    @KafkaListener(topics = Topics.DOCTOR_PROFILE_REJECTED)
    public void onProfileRejected(String payload) {
        DoctorProfileRejectedEvent event = jsonMapper.readValue(payload, DoctorProfileRejectedEvent.class);
        authService.deleteRejectedDoctor(event.userId(), event.reason());
    }
}
