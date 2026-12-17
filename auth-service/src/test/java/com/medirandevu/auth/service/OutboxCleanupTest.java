package com.medirandevu.auth.service;

import com.medirandevu.auth.repository.OutboxEventRepository;
import com.medirandevu.auth.service.classes.OutboxCleanup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** The batching loop; which rows the query deletes is tested in OutboxCleanupDbTest. */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class OutboxCleanupTest {

    @Mock OutboxEventRepository eventRepository;

    private OutboxCleanup cleanup() {
        return new OutboxCleanup(eventRepository, Duration.ofDays(7));
    }

    @Test
    void keepsDeletingWhileBatchesAreFull(CapturedOutput output) {
        when(eventRepository.deleteSentBefore(any())).thenReturn(1000, 1000, 3);

        cleanup().deleteOldSentEvents();

        verify(eventRepository, times(3)).deleteSentBefore(any());
        assertThat(output).contains("Deleted 2003 sent outbox events");
    }

    @Test
    void stopsAfterOneCallWhenTheFirstBatchIsNotFull() {
        when(eventRepository.deleteSentBefore(any())).thenReturn(5);

        cleanup().deleteOldSentEvents();

        verify(eventRepository, times(1)).deleteSentBefore(any());
    }

    @Test
    void everyBatchUsesTheSameCutoffOfNowMinusRetention() {
        when(eventRepository.deleteSentBefore(any())).thenReturn(1000, 0);
        LocalDateTime before = LocalDateTime.now().minusDays(7);

        cleanup().deleteOldSentEvents();

        LocalDateTime after = LocalDateTime.now().minusDays(7);
        ArgumentCaptor<LocalDateTime> cutoffs = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(eventRepository, times(2)).deleteSentBefore(cutoffs.capture());
        assertThat(cutoffs.getAllValues()).hasSize(2).allSatisfy(c -> assertThat(c).isBetween(before, after));
        // Computed once: a cutoff moving between batches would be a bug
        assertThat(cutoffs.getAllValues().get(0)).isEqualTo(cutoffs.getAllValues().get(1));
    }

    @Test
    void logsNothingWhenThereIsNothingToDelete(CapturedOutput output) {
        when(eventRepository.deleteSentBefore(any())).thenReturn(0);

        cleanup().deleteOldSentEvents();

        assertThat(output).doesNotContain("Deleted");
    }
}
