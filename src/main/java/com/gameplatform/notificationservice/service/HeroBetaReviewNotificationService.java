package com.gameplatform.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gameplatform.notificationservice.domain.entity.HeroBetaReviewNotificationInbox;
import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import com.gameplatform.notificationservice.repository.jpa.HeroBetaReviewNotificationInboxRepository;
import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.UnsupportedEncodingException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class HeroBetaReviewNotificationService {

    private final HeroBetaReviewNotificationInboxRepository inbox;
    private final ObjectMapper objectMapper;
    private final HeroBetaReviewMailer mailer;
    private final Clock clock;

    @Value("${app.hero-beta-review.retry.max-attempts}")
    private int maxAttempts;

    @Value("${app.hero-beta-review.retry.delay-minutes}")
    private long delayMinutes;

    @Value("${app.hero-beta-review.retry.batch-size}")
    private int batchSize;

    @Transactional
    public boolean store(HeroBetaReviewRequiredEvent event) {
        return inbox.insertPending(UUID.randomUUID(), event.eventId(),
                objectMapper.valueToTree(event).toString(), OffsetDateTime.now(clock)) == 1;
    }

    public List<UUID> dueEventIds() {
        return inbox.findDueEventIds(OffsetDateTime.now(clock), maxAttempts, batchSize);
    }

    @Transactional
    public void deliver(UUID eventId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        HeroBetaReviewNotificationInbox row = inbox.lockDueEvent(eventId, now, maxAttempts).orElse(null);
        if (row == null) {
            return;
        }
        HeroBetaReviewRequiredEvent event = objectMapper.convertValue(row.getPayload(), HeroBetaReviewRequiredEvent.class);
        row.startAttempt(now);
        try {
            mailer.send(event);
            row.complete(OffsetDateTime.now(clock));
            log.info("Sent beta review email: eventId={}, heroes={}, attempt={}",
                    eventId, event.heroes().size(), row.getAttemptCount());
        } catch (MessagingException | UnsupportedEncodingException | MailException exception) {
            OffsetDateTime nextRetry = row.getAttemptCount() < maxAttempts
                    ? OffsetDateTime.now(clock).plusMinutes(delayMinutes) : null;
            row.fail(exception.getMessage(), nextRetry);
            log.error("Beta review delivery failed: eventId={}, attempt={}, nextRetry={}",
                    eventId, row.getAttemptCount(), nextRetry, exception);
        }
    }
}
