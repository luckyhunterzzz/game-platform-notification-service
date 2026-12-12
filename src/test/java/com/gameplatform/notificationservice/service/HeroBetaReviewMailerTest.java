package com.gameplatform.notificationservice.service;

import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent.HeroItem;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HeroBetaReviewMailerTest {

    @Test
    void sendsOneUtf8MessageWithAllHeroesEvenWhenThereAreMoreThanTwenty() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        Session session = Session.getInstance(new Properties());
        MimeMessage message = new MimeMessage(session);
        when(sender.createMimeMessage()).thenReturn(message);
        URI url = URI.create("https://example.com/admin/heroes");
        HeroBetaReviewMailer mailer = new HeroBetaReviewMailer(sender, "game@example.com",
                "GameOps Platform", "admin@example.com", url);
        var heroes = LongStream.rangeClosed(1, 25)
                .mapToObj(id -> new HeroItem(id, id == 1 ? "Лёд <img> & Свет" : id == 2 ? null : "Герой " + id,
                        "hero-" + id, LocalDate.of(2026, 12, 31)))
                .toList();
        mailer.send(new HeroBetaReviewRequiredEvent(UUID.randomUUID(),
                OffsetDateTime.parse("2026-12-31T12:00:00+04:00"), heroes));

        verify(sender).createMimeMessage();
        verify(sender).send(message);
        verifyNoMoreInteractions(sender);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        message.writeTo(bytes);
        MimeMessage received = new MimeMessage(session, new ByteArrayInputStream(bytes.toByteArray()));
        assertThat(received.getAllRecipients()).extracting(Object::toString).containsExactly("admin@example.com");
        assertThat(received.getSubject()).isEqualTo("Герои из беты — требуется проверка (25)");
        String html = findPart(received, "text/html");
        String text = findPart(received, "text/plain");
        assertThat(html).contains("Лёд &lt;img&gt; &amp; Свет", "href=\"" + url + "\"")
                .doesNotContain("<img>").containsOnlyOnce("Герой 25");
        assertThat(text).contains("Лёд <img> & Свет", url.toString());
        for (String body : new String[]{html, text}) {
            assertThat(body).contains("hero-2", "31.12.2026", "08:00 UTC", "DRAFT", "READY", "превью");
            for (int i = 3; i <= 25; i++) {
                assertThat(body).contains("Герой " + i);
            }
        }
    }

    private String findPart(Part part, String type) throws Exception {
        if (part.isMimeType(type)) {
            return (String) part.getContent();
        }
        if (part.getContent() instanceof Multipart parts) {
            for (int i = 0; i < parts.getCount(); i++) {
                String found = findPart(parts.getBodyPart(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
