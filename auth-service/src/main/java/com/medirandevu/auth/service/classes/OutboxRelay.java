package com.medirandevu.auth.service.classes;

import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxRelay {
    private final OutboxEventRepository eventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void publishPending() throws Exception {
        for (OutboxEvent event : eventRepository.findUnsentForUpdate()) {
            kafkaTemplate.send(event.getEventType().getTopic(), event.getPayload()).get(10, TimeUnit.SECONDS);
            event.setSentAt(LocalDateTime.now());
        }
    }
}
