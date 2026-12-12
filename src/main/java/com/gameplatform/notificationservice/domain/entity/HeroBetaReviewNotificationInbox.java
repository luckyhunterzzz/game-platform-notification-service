package com.gameplatform.notificationservice.domain.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "hero_beta_review_notification_inbox")
@Getter
public class HeroBetaReviewNotificationInbox {
    public enum Status { PENDING, COMPLETED, FAILED }

    @Id
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private Status status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "last_attempt_at")
    private OffsetDateTime lastAttemptAt;

    @Column(name = "next_retry_at")
    private OffsetDateTime nextRetryAt;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    public void startAttempt(OffsetDateTime now) {
        attemptCount++;
        lastAttemptAt = now;
    }

    public void complete(OffsetDateTime now) {
        status = Status.COMPLETED;
        processedAt = now;
        errorMessage = null;
        nextRetryAt = null;
    }

    public void fail(String error, OffsetDateTime nextRetry) {
        status = Status.FAILED;
        errorMessage = error == null ? "Mail delivery failed" : error.substring(0, Math.min(error.length(), 1000));
        nextRetryAt = nextRetry;
    }
}
