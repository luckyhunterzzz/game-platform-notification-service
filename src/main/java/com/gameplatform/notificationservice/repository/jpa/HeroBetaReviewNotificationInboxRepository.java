package com.gameplatform.notificationservice.repository.jpa;

import com.gameplatform.notificationservice.domain.entity.HeroBetaReviewNotificationInbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HeroBetaReviewNotificationInboxRepository extends JpaRepository<HeroBetaReviewNotificationInbox, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO hero_beta_review_notification_inbox
                (id, event_id, payload, status, created_at, next_retry_at)
            VALUES (:id, :eventId, CAST(:payload AS jsonb), 'PENDING', :now, :now)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertPending(@Param("id") UUID id, @Param("eventId") UUID eventId,
                      @Param("payload") String payload, @Param("now") OffsetDateTime now);

    @Query(value = """
            SELECT event_id FROM hero_beta_review_notification_inbox
            WHERE next_retry_at <= :now AND attempt_count < :maxAttempts
            ORDER BY next_retry_at, event_id
            LIMIT :batchSize
            """, nativeQuery = true)
    List<UUID> findDueEventIds(@Param("now") OffsetDateTime now, @Param("maxAttempts") int maxAttempts,
                               @Param("batchSize") int batchSize);

    @Query(value = """
            SELECT * FROM hero_beta_review_notification_inbox
            WHERE event_id = :eventId AND next_retry_at <= :now AND attempt_count < :maxAttempts
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<HeroBetaReviewNotificationInbox> lockDueEvent(@Param("eventId") UUID eventId,
                                                          @Param("now") OffsetDateTime now,
                                                          @Param("maxAttempts") int maxAttempts);
}
