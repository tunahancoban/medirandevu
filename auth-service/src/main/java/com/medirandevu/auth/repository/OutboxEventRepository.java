package com.medirandevu.auth.repository;

import com.medirandevu.auth.entity.OutboxEvent;
import com.medirandevu.auth.entity.OutboxEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {
    @Query(value = """
            SELECT * FROM outbox_events
            WHERE sent_at IS null 
            ORDER BY created_at
            LIMIT 100
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findUnsentForUpdate();

    /** The latest event of this type about the user, e.g. the profile data of a doctor account. */
    Optional<OutboxEvent> findFirstByAggregateIdAndEventTypeOrderByIdDesc(Long aggregateId, OutboxEventType eventType);

    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM outbox_events
            WHERE id IN (
                SELECT o.id FROM outbox_events o
                WHERE o.sent_at < :cutoff
                AND NOT EXISTS (SELECT 1 FROM users u
                                  WHERE u.id = o.aggregate_id AND u.status = 'PENDING_PROFILE')
                LIMIT 1000
                )
        """, nativeQuery = true)
    int deleteSentBefore(@Param("cutoff") LocalDateTime cutoff);
}
