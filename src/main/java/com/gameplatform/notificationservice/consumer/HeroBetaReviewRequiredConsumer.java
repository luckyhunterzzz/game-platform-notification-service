package com.gameplatform.notificationservice.consumer;

import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import com.gameplatform.notificationservice.service.HeroBetaReviewNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HeroBetaReviewRequiredConsumer {

    private final HeroBetaReviewNotificationService notifications;

    @KafkaListener(
            topics = "${app.kafka.topics.hero-beta-review-required}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "heroBetaReviewRequiredKafkaListenerContainerFactory"
    )
    public void handle(HeroBetaReviewRequiredEvent event, Acknowledgment acknowledgment) {
        boolean inserted = notifications.store(event);
        acknowledgment.acknowledge();
        if (!inserted) {
            log.info("Ignoring duplicate beta review event {}", event.eventId());
            return;
        }

        try {
            notifications.deliver(event.eventId());
        } catch (RuntimeException exception) {
            // The committed PENDING row can still be picked up by the scheduler.
            log.error("Could not process saved beta review event {}", event.eventId(), exception);
        }
    }
}
