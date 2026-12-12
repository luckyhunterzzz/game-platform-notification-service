package com.gameplatform.notificationservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.hero-beta-review.retry.enabled", havingValue = "true")
public class HeroBetaReviewNotificationRetryScheduler {

    private final HeroBetaReviewNotificationService notifications;

    @Scheduled(cron = "${app.hero-beta-review.retry.cron}", zone = "UTC")
    public void retryDueNotifications() {
        for (UUID eventId : notifications.dueEventIds()) {
            try {
                notifications.deliver(eventId);
            } catch (RuntimeException exception) {
                log.error("Could not process pending beta review event {}", eventId, exception);
            }
        }
    }
}
