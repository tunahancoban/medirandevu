package com.medirandevu.auth.service;

import com.medirandevu.auth.entity.AccountStatus;
import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.entity.OutboxEventType;
import com.medirandevu.auth.entity.User;
import com.medirandevu.auth.repository.OutboxEventRepository;
import com.medirandevu.auth.repository.UserRepository;
import com.medirandevu.auth.service.classes.OutboxCleanup;
import com.medirandevu.common.security.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The cleanup query against the real local Postgres (auth_db): the rules live in the SQL, so a
 * mock cannot check them. Every test runs in a transaction that is rolled back at the end, so
 * nothing stays in the database (the relay runs in its own transaction and never sees these rows).
 */
@SpringBootTest
@Transactional
class OutboxCleanupDbTest {

    private static final LocalDateTime NOW = LocalDateTime.now();
    private static final LocalDateTime CUTOFF = NOW.minusDays(7);

    @Autowired OutboxEventRepository eventRepository;
    @Autowired UserRepository userRepository;
    @Autowired OutboxCleanup cleanup;

    private Long doctor(AccountStatus status) {
        return userRepository.saveAndFlush(User.builder()
                .email("cleanup-" + UUID.randomUUID() + "@test.local")
                .passwordHash("hash")
                .role(Role.DOCTOR)
                .status(status)
                .build()).getId();
    }

    private Long event(Long userId, LocalDateTime sentAt) {
        return eventRepository.saveAndFlush(OutboxEvent.builder()
                .eventType(OutboxEventType.DOCTOR_ACCOUNT_CREATED)
                .aggregateId(userId)
                .payload("{\"userId\":" + userId + "}")
                .sentAt(sentAt)
                .build()).getId();
    }

    @Test
    void deletesOnlyOldSentEventsOfAccountsNoLongerPending() {
        Long active = doctor(AccountStatus.ACTIVE);
        Long pending = doctor(AccountStatus.PENDING_PROFILE);

        Long unsent = event(active, null);
        Long recent = event(active, NOW.minusDays(2));
        Long oldOfPending = event(pending, NOW.minusDays(10));
        Long oldOfActive = event(active, NOW.minusDays(10));

        eventRepository.deleteSentBefore(CUTOFF);

        // existsById runs a query, so it sees the database, not cached entities
        assertThat(eventRepository.existsById(unsent)).as("unsent: not in Kafka yet").isTrue();
        assertThat(eventRepository.existsById(recent)).as("sent 2 days ago: inside retention").isTrue();
        assertThat(eventRepository.existsById(oldOfPending)).as("pending account: needed by 'Tekrar dene'").isTrue();
        assertThat(eventRepository.existsById(oldOfActive)).as("old and done: deleted").isFalse();
    }

    @Test
    void deletesOldEventsOfDeletedAccounts() {
        // A rejected doctor's account is deleted; its event must not stay forever
        Long gone = doctor(AccountStatus.PENDING_PROFILE);
        Long orphan = event(gone, NOW.minusDays(10));
        userRepository.deleteById(gone);
        userRepository.flush();

        eventRepository.deleteSentBefore(CUTOFF);

        assertThat(eventRepository.existsById(orphan)).isFalse();
    }

    @Test
    void deletesAtMost1000RowsPerCall() {
        Long active = doctor(AccountStatus.ACTIVE);
        IntStream.range(0, 1005).forEach(i -> event(active, NOW.minusDays(10)));

        // Other old rows already in auth_db may be deleted too, so only the batch size is exact
        assertThat(eventRepository.deleteSentBefore(CUTOFF)).isEqualTo(1000);
        assertThat(eventRepository.deleteSentBefore(CUTOFF)).isGreaterThanOrEqualTo(5);
    }

    @Test
    void theJobDeletesEveryBatch() {
        Long active = doctor(AccountStatus.ACTIVE);
        List<Long> ids = IntStream.range(0, 1005).mapToObj(i -> event(active, NOW.minusDays(10))).toList();

        cleanup.deleteOldSentEvents();   // retention from application.properties (7d)

        assertThat(ids).noneMatch(eventRepository::existsById);
    }
}
