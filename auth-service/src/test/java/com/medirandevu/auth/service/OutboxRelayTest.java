package com.medirandevu.auth.service;

import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.entity.OutboxEventType;
import com.medirandevu.auth.repository.OutboxEventRepository;
import com.medirandevu.auth.service.classes.OutboxRelay;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    private static final String TOPIC = OutboxEventType.DOCTOR_ACCOUNT_CREATED.getTopic();

    @Mock OutboxEventRepository eventRepository;
    @Mock KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks OutboxRelay relay;

    private static OutboxEvent unsent(long id, String payload) {
        return OutboxEvent.builder()
                .id(id)
                .eventType(OutboxEventType.DOCTOR_ACCOUNT_CREATED)
                .payload(payload)
                .build();
    }

    @Test
    void sendsEachEventToItsTopicAndMarksItSent() throws Exception {
        OutboxEvent first = unsent(1L, "{\"userId\":1}");
        OutboxEvent second = unsent(2L, "{\"userId\":2}");
        when(eventRepository.findUnsentForUpdate()).thenReturn(List.of(first, second));
        when(kafkaTemplate.send(anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(null));

        relay.publishPending();

        // In order, so the oldest event goes first
        var inOrder = inOrder(kafkaTemplate);
        inOrder.verify(kafkaTemplate).send(TOPIC, "{\"userId\":1}");
        inOrder.verify(kafkaTemplate).send(TOPIC, "{\"userId\":2}");
        assertThat(first.getSentAt()).isNotNull();
        assertThat(second.getSentAt()).isNotNull();
    }

    @Test
    void doesNothingWhenThereIsNoUnsentEvent() throws Exception {
        when(eventRepository.findUnsentForUpdate()).thenReturn(List.of());

        relay.publishPending();

        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void failedSendLeavesEventUnsentAndStopsTheRun() {
        OutboxEvent first = unsent(1L, "{\"userId\":1}");
        OutboxEvent second = unsent(2L, "{\"userId\":2}");
        when(eventRepository.findUnsentForUpdate()).thenReturn(List.of(first, second));
        when(kafkaTemplate.send(TOPIC, "{\"userId\":1}"))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("kafka down")));

        // The exception must escape, so @Transactional rolls back and the next run retries
        assertThatThrownBy(() -> relay.publishPending())
                .isInstanceOf(ExecutionException.class)
                .hasRootCauseMessage("kafka down");

        assertThat(first.getSentAt()).isNull();
        assertThat(second.getSentAt()).isNull();
        verify(kafkaTemplate, never()).send(TOPIC, "{\"userId\":2}");
    }
}
