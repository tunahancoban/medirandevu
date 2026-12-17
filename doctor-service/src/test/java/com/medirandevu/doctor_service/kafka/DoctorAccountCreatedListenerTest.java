package com.medirandevu.doctor_service.kafka;

import com.medirandevu.common.error.ResourceNotFoundException;
import com.medirandevu.common.event.DoctorAccountCreatedEvent;
import com.medirandevu.common.event.DoctorProfileCreatedEvent;
import com.medirandevu.common.event.DoctorProfileRejectedEvent;
import com.medirandevu.common.event.Topics;
import com.medirandevu.doctor_service.service.interfaces.DoctorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorAccountCreatedListenerTest {

    private static final String PAYLOAD =
            "{\"userId\":7,\"departmentId\":3,\"firstName\":\"Ayşe\",\"lastName\":\"Yılmaz\",\"title\":\"Uzm. Dr.\"}";
    private static final DoctorAccountCreatedEvent EVENT =
            new DoctorAccountCreatedEvent(7L, 3L, "Ayşe", "Yılmaz", "Uzm. Dr.");

    @Mock DoctorService doctorService;
    @Mock KafkaTemplate<String, String> kafkaTemplate;
    // A real mapper, so the test reads and writes the JSON exactly as in production
    @Spy JsonMapper jsonMapper = JsonMapper.builder().build();

    @InjectMocks DoctorAccountCreatedListener listener;

    private void kafkaAccepts() {
        when(kafkaTemplate.send(anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
    }

    /** Returns the JSON sent to the given topic. */
    private String sentTo(String topic) {
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(topic), payload.capture());
        verifyNoMoreInteractions(kafkaTemplate);
        return payload.getValue();
    }

    @Test
    void createsProfileAndRepliesProfileCreated() throws Exception {
        when(doctorService.createFromEvent(EVENT)).thenReturn(42L);
        kafkaAccepts();

        listener.onDoctorAccountCreated(PAYLOAD);

        String reply = sentTo(Topics.DOCTOR_PROFILE_CREATED);
        assertThat(jsonMapper.readValue(reply, DoctorProfileCreatedEvent.class))
                .isEqualTo(new DoctorProfileCreatedEvent(7L, 42L));
    }

    @Test
    void missingDepartmentRepliesProfileRejectedWithoutThrowing() throws Exception {
        when(doctorService.createFromEvent(EVENT))
                .thenThrow(new ResourceNotFoundException("Bölüm bulunamadı: 3"));
        kafkaAccepts();

        // No exception: the message is handled, so it is neither retried nor sent to the DLT
        listener.onDoctorAccountCreated(PAYLOAD);

        String reply = sentTo(Topics.DOCTOR_PROFILE_REJECTED);
        assertThat(jsonMapper.readValue(reply, DoctorProfileRejectedEvent.class))
                .isEqualTo(new DoctorProfileRejectedEvent(7L, "Bölüm bulunamadı: 3"));
    }

    @Test
    void failedReplyThrowsSoTheMessageIsRetried() {
        when(doctorService.createFromEvent(EVENT)).thenReturn(42L);
        when(kafkaTemplate.send(anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("kafka down")));

        // The error handler retries; the retry finds the existing profile and sends the reply again
        assertThatThrownBy(() -> listener.onDoctorAccountCreated(PAYLOAD))
                .isInstanceOf(ExecutionException.class)
                .hasRootCauseMessage("kafka down");
    }

    @Test
    void otherServiceErrorsAreNotTurnedIntoARejection() {
        // e.g. the database is down: this must be retried, never answered with "rejected"
        // (a rejection deletes the account in auth-service)
        when(doctorService.createFromEvent(EVENT)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> listener.onDoctorAccountCreated(PAYLOAD))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void brokenJsonThrowsJacksonExceptionSoTheMessageGoesToTheDlt() {
        // KafkaConfig marks JacksonException as not retryable
        assertThatThrownBy(() -> listener.onDoctorAccountCreated("{not json"))
                .isInstanceOf(JacksonException.class);

        verifyNoInteractions(doctorService, kafkaTemplate);
    }
}
