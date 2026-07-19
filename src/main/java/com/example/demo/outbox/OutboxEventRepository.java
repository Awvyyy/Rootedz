package com.example.demo.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query(value = """
        SELECT *
        FROM outbox_events
        WHERE (
                status = 'PENDING'
                AND next_attempt_at <= :now
           )
           OR (
                status = 'PROCESSING'
                AND (processing_at IS NULL OR processing_at <= :staleBefore)
           )
        ORDER BY created_at
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEvent> findClaimableForUpdate(
            @Param("now") LocalDateTime now,
            @Param("staleBefore") LocalDateTime staleBefore,
            @Param("limit") int limit
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        WITH expired AS (
            SELECT id
            FROM outbox_events
            WHERE status = 'SENT'
              AND sent_at < :cutoff
            ORDER BY sent_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
        )
        DELETE FROM outbox_events AS event
        USING expired
        WHERE event.id = expired.id
        """, nativeQuery = true)
    int deleteSentBefore(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("limit") int limit
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        WITH expired AS (
            SELECT id
            FROM outbox_events
            WHERE status = 'FAILED'
              AND updated_at < :cutoff
            ORDER BY updated_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
        )
        DELETE FROM outbox_events AS event
        USING expired
        WHERE event.id = expired.id
        """, nativeQuery = true)
    int deleteFailedBefore(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("limit") int limit
    );

    long countByStatus(OutboxStatus status);
}
