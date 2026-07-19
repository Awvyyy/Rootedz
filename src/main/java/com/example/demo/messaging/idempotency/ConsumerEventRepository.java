package com.example.demo.messaging.idempotency;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface ConsumerEventRepository extends JpaRepository<ConsumerEvent, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO consumer_events (
                event_id,
                consumer_name,
                status,
                attempts,
                created_at,
                updated_at
            )
            VALUES (
                :eventId,
                :consumerName,
                'PROCESSING',
                1,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (event_id, consumer_name) DO NOTHING
            """, nativeQuery = true)
    int insertProcessingIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("consumerName") String consumerName
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select event
            from ConsumerEvent event
            where event.eventId = :eventId
             and event.consumerName = :consumerName
""")
    Optional<ConsumerEvent> findForUpdate(
            UUID eventId,
            String consumerName
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            WITH expired AS (
                SELECT id
                FROM consumer_events
                WHERE status = 'PROCESSED'
                  AND updated_at < :cutoff
                ORDER BY updated_at
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
            )
            DELETE FROM consumer_events AS event
            USING expired
            WHERE event.id = expired.id
            """, nativeQuery = true)
    int deleteProcessedBefore(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("limit") int limit
    );
}
