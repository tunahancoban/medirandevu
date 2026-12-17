package com.medirandevu.auth.service.classes;

import com.medirandevu.auth.repository.OutboxEventRepository;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
@Slf4j
public class OutboxCleanup {
    static final int BATCH_SIZE = 1000;

    private final OutboxEventRepository eventRepository;
    private final Duration retention;

    public OutboxCleanup(OutboxEventRepository eventRepository, @Value("${app.outbox.retention}") Duration retention) {
        this.eventRepository = eventRepository;
        this.retention = retention;
    }

    @Scheduled(cron = "${app.outbox.cleanup-cron}")
    public void deleteOldSentEvents() {
        LocalDateTime cutoff = LocalDateTime.now().minus(retention);
        int total = 0;
        int deleted;
        do {
            deleted = eventRepository.deleteSentBefore(cutoff);
            total += deleted;
        } while (deleted == BATCH_SIZE);   // a full batch: there may be more

        if (total > 0) {
            log.info("Deleted {} sent outbox events older than {}", total, retention);
        }
    }
}
