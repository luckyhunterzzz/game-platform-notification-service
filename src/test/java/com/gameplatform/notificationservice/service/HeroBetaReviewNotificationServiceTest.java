package com.gameplatform.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.gameplatform.notificationservice.consumer.HeroBetaReviewRequiredConsumer;
import com.gameplatform.notificationservice.domain.entity.HeroBetaReviewNotificationInbox;
import com.gameplatform.notificationservice.domain.entity.HeroBetaReviewNotificationInbox.Status;
import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import com.gameplatform.notificationservice.repository.jpa.HeroBetaReviewNotificationInboxRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.mail.MailSendException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class HeroBetaReviewNotificationServiceTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-31T08:00:00Z");
    private final Clock clock = mock(Clock.class);
    private final HeroBetaReviewNotificationInboxRepository inbox = mock(HeroBetaReviewNotificationInboxRepository.class);
    private final HeroBetaReviewMailer mailer = mock(HeroBetaReviewMailer.class);
    private final Acknowledgment ack = mock(Acknowledgment.class);
    private final HeroBetaReviewNotificationService service = new HeroBetaReviewNotificationService(inbox, mapper, mailer, clock);
    private final HeroBetaReviewRequiredConsumer consumer = new HeroBetaReviewRequiredConsumer(service);
    private final HeroBetaReviewNotificationRetryScheduler scheduler = new HeroBetaReviewNotificationRetryScheduler(service);
    private final UUID id = UUID.randomUUID();
    private final HeroBetaReviewRequiredEvent event = new HeroBetaReviewRequiredEvent(id, now,
            List.of(new HeroBetaReviewRequiredEvent.HeroItem(1L, "Герой", "hero", now.toLocalDate())));
    private final HeroBetaReviewNotificationInbox row = new HeroBetaReviewNotificationInbox();

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(now.toInstant());
        ReflectionTestUtils.setField(service, "maxAttempts", 5);
        ReflectionTestUtils.setField(service, "delayMinutes", 15L);
        ReflectionTestUtils.setField(service, "batchSize", 20);
        ReflectionTestUtils.setField(row, "payload", mapper.valueToTree(event));
    }

    @Test
    void storesBeforeAcknowledgingAndSkipsRedeliveredEvent() throws Exception {
        String payload = mapper.valueToTree(event).toString();
        when(inbox.insertPending(any(), eq(id), eq(payload), eq(now))).thenReturn(1, 0);
        when(inbox.lockDueEvent(id, now, 5)).thenReturn(Optional.of(row));

        consumer.handle(event, ack);
        consumer.handle(event, ack);

        InOrder order = inOrder(inbox, ack, mailer);
        order.verify(inbox).insertPending(any(), eq(id), eq(payload), eq(now));
        order.verify(ack).acknowledge();
        order.verify(mailer).send(event);
        verify(ack, times(2)).acknowledge();
        verify(mailer, times(1)).send(event);
        assertThat(row.getStatus()).isEqualTo(Status.COMPLETED);
        assertThat(row.getProcessedAt()).isEqualTo(now);
        assertThat(row.getAttemptCount()).isOne();
        assertThat(row.getNextRetryAt()).isNull();
    }

    @Test
    void databaseFailureDoesNotAcknowledgeOrSend() {
        when(inbox.insertPending(any(), any(), any(), any())).thenThrow(new DataAccessResourceFailureException("offline"));
        assertThatThrownBy(() -> consumer.handle(event, ack)).isInstanceOf(DataAccessResourceFailureException.class);
        verifyNoInteractions(ack, mailer);
    }

    @Test
    void smtpFailureIsSavedAndRetryClearsTheError() throws Exception {
        OffsetDateTime retryAt = now.plusMinutes(15);
        when(inbox.insertPending(any(), any(), any(), any())).thenReturn(1);
        when(inbox.lockDueEvent(id, now, 5)).thenReturn(Optional.of(row));
        doThrow(new MailSendException("SMTP unavailable")).doNothing().when(mailer).send(event);
        consumer.handle(event, ack);
        verify(ack).acknowledge();
        assertThat(row.getStatus()).isEqualTo(Status.FAILED);
        assertThat(row.getErrorMessage()).contains("SMTP unavailable");
        assertThat(row.getNextRetryAt()).isEqualTo(retryAt);

        when(clock.instant()).thenReturn(retryAt.toInstant());
        when(inbox.findDueEventIds(retryAt, 5, 20)).thenReturn(List.of(id));
        when(inbox.lockDueEvent(id, retryAt, 5)).thenReturn(Optional.of(row));
        scheduler.retryDueNotifications();
        verify(mailer, times(2)).send(event);
        assertThat(row.getStatus()).isEqualTo(Status.COMPLETED);
        assertThat(row.getAttemptCount()).isEqualTo(2);
        assertThat(row.getErrorMessage()).isNull();
        assertThat(row.getLastAttemptAt()).isEqualTo(retryAt);
        assertThat(row.getNextRetryAt()).isNull();
    }

    @Test
    void stopsAfterFiveAttempts() throws Exception {
        ReflectionTestUtils.setField(row, "attemptCount", 4);
        when(inbox.lockDueEvent(id, now, 5)).thenReturn(Optional.of(row));
        doThrow(new MailSendException("x".repeat(1500))).when(mailer).send(event);
        service.deliver(id);
        assertThat(row.getStatus()).isEqualTo(Status.FAILED);
        assertThat(row.getAttemptCount()).isEqualTo(5);
        assertThat(row.getNextRetryAt()).isNull();
        assertThat(row.getErrorMessage()).hasSize(1000);
    }

    @Test
    void schedulerRecoversPendingEmailAndSkipsLockedRows() throws Exception {
        UUID locked = UUID.randomUUID();
        when(inbox.findDueEventIds(now, 5, 20)).thenReturn(List.of(locked, id));
        when(inbox.lockDueEvent(locked, now, 5)).thenReturn(Optional.empty());
        when(inbox.lockDueEvent(id, now, 5)).thenReturn(Optional.of(row));
        scheduler.retryDueNotifications();
        verify(mailer).send(event);
        assertThat(row.getStatus()).isEqualTo(Status.COMPLETED);
    }
}
