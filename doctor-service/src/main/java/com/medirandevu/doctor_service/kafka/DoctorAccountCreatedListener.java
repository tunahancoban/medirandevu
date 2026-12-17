package com.medirandevu.doctor_service.kafka;

import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.common.event.DoctorAccountCreatedEvent;
import com.medirandevu.common.event.DoctorProfileCreatedEvent;
import com.medirandevu.common.event.DoctorProfileRejectedEvent;
import com.medirandevu.common.event.Topics;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class DoctorAccountCreatedListener {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final DoctorService doctorService;
    private final JsonMapper jsonMapper;

    /**
     * Creates the profile, then replies to auth-service. The reply is sent after createFromEvent
     * has committed, so "created" is never sent for a profile that was rolled back.
     */
    @KafkaListener(topics = Topics.DOCTOR_ACCOUNT_CREATED)
    public void onDoctorAccountCreated(String payload) throws Exception {
        DoctorAccountCreatedEvent event = jsonMapper.readValue(payload, DoctorAccountCreatedEvent.class);
        try {
            Long doctorId = doctorService.createFromEvent(event);
            send(Topics.DOCTOR_PROFILE_CREATED, new DoctorProfileCreatedEvent(event.userId(), doctorId));
        } catch (ResourceNotFoundException e) {
            // Missing or inactive department: retrying won't help, so this is a result, not an error
            log.warn("Rejecting doctor profile for user {}: {}", event.userId(), e.getMessage());
            send(Topics.DOCTOR_PROFILE_REJECTED, new DoctorProfileRejectedEvent(event.userId(), e.getMessage()));
        }
    }

    // Waits for Kafka: a failed send throws, so the error handler retries the whole message
    private void send(String topic, Object event) throws Exception {
        kafkaTemplate.send(topic, jsonMapper.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
    }
}
