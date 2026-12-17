package com.medirandevu.auth.kafka;

import com.medirandevu.auth.service.interfaces.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class DoctorProfileListenerTest {

    @Mock AuthService authService;
    // A real mapper, so the test reads the JSON exactly as doctor-service writes it
    @Spy JsonMapper jsonMapper = JsonMapper.builder().build();

    @InjectMocks DoctorProfileListener listener;

    @Test
    void profileCreatedActivatesTheAccount() {
        listener.onProfileCreated("{\"userId\":7,\"doctorId\":42}");

        verify(authService).activateDoctor(7L);
        verifyNoMoreInteractions(authService);
    }

    @Test
    void profileRejectedDeletesTheAccountWithTheReason() {
        listener.onProfileRejected("{\"userId\":7,\"reason\":\"Bölüm bulunamadı: 3\"}");

        verify(authService).deleteRejectedDoctor(7L, "Bölüm bulunamadı: 3");
        verifyNoMoreInteractions(authService);
    }

    @Test
    void brokenCreatedMessageGoesToTheDlt() {
        // KafkaTopicConfig marks JacksonException as not retryable
        assertThatThrownBy(() -> listener.onProfileCreated("{not json"))
                .isInstanceOf(JacksonException.class);

        verifyNoInteractions(authService);
    }

    @Test
    void brokenRejectedMessageGoesToTheDlt() {
        assertThatThrownBy(() -> listener.onProfileRejected("{not json"))
                .isInstanceOf(JacksonException.class);

        verifyNoInteractions(authService);
    }
}
