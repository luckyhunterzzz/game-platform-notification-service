package com.gameplatform.notificationservice.service;

import com.gameplatform.notificationservice.domain.event.HeroBetaReviewRequiredEvent;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class HeroBetaReviewMailer {

    private static final DateTimeFormatter RELEASE_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter PROCESSED_AT = DateTimeFormatter
            .ofPattern("d MMMM yyyy 'г.,' HH:mm 'UTC'", Locale.forLanguageTag("ru"))
            .withZone(ZoneOffset.UTC);
    private static final List<String> CHECKLIST = List.of(
            "Заменить основные изображения героев (RU и EN) и превью.",
            "Сверить базовые характеристики с игрой.",
            "Проверить активные и пассивные навыки.",
            "Проверить семейства, классы и теги.",
            "Перевести проверенные карточки в статус READY."
    );

    private final JavaMailSender mailSender;
    private final String from;
    private final String displayName;
    private final String recipient;
    private final URI adminUrl;

    public HeroBetaReviewMailer(JavaMailSender mailSender,
                                @Value("${app.mail.from}") String from,
                                @Value("${app.mail.from-display-name}") String displayName,
                                @Value("${app.mail.admin-recipient}") String recipient,
                                @Value("${app.hero-beta-review.admin-url}") URI adminUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.displayName = displayName;
        this.recipient = recipient;
        this.adminUrl = adminUrl;
    }

    public void send(HeroBetaReviewRequiredEvent event) throws MessagingException, UnsupportedEncodingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom(from, displayName);
        helper.setTo(recipient);
        helper.setSubject("Герои из беты — требуется проверка (" + event.heroes().size() + ")");
        helper.setText(plainText(event), html(event));
        mailSender.send(message);
    }

    private String plainText(HeroBetaReviewRequiredEvent event) {
        String heroes = event.heroes().stream()
                .map(hero -> "%d | %s | %s | DRAFT".formatted(
                        hero.heroId(), hero.displayName(), RELEASE_DATE.format(hero.releaseDate())))
                .collect(Collectors.joining("\n"));
        return """
                GameOps Platform · Герои из беты

                Наступила плановая дата выхода. Карточки переведены из BETA в DRAFT.
                Дата обработки: %s
                Количество героев: %d

                ID | Герой | Дата выхода | Статус
                %s

                Что проверить
                ☐ %s

                Управление героями: %s
                Это автоматическое уведомление. Отвечать на него не нужно.
                """.formatted(PROCESSED_AT.format(event.createdAt()), event.heroes().size(),
                heroes, String.join("\n☐ ", CHECKLIST), adminUrl);
    }

    private String html(HeroBetaReviewRequiredEvent event) {
        String rows = event.heroes().stream()
                .map(hero -> """
                        <tr style="border-top:1px solid #334155">
                          <td style="padding:10px 4px;color:#b5c3d6">%d</td>
                          <td style="padding:10px 4px;overflow-wrap:anywhere"><strong>%s</strong></td>
                          <td style="padding:10px 4px;white-space:nowrap">%s</td>
                          <td style="padding:10px 4px"><span style="background:#44351d;color:#ffda80;padding:4px 6px;border-radius:4px;font-size:11px;font-weight:bold">DRAFT</span></td>
                        </tr>
                        """.formatted(hero.heroId(), escape(hero.displayName()), RELEASE_DATE.format(hero.releaseDate())))
                .collect(Collectors.joining());
        String tasks = CHECKLIST.stream()
                .map(task -> "<div style=\"margin-bottom:6px\"><span style=\"color:#ffda80\">☐</span> " + task + "</div>")
                .collect(Collectors.joining());
        return """
                <!doctype html>
                <html lang="ru"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                <body style="margin:0;background:#0b1120;color:#f1f5f9;font:15px/1.5 Arial,sans-serif">
                <div style="max-width:620px;margin:0 auto;padding:24px 14px;background:#151f31;border-top:4px solid #ecc369">
                  <div style="color:#ffda80;font-weight:bold;letter-spacing:1px">GAMEOPS PLATFORM</div>
                  <h1 style="font-size:24px;margin:16px 0 8px">Герои из беты ждут проверки</h1>
                  <p style="margin:0 0 14px">Наступила плановая дата выхода. Карточки переведены из <b>BETA</b> в <b>DRAFT</b>.</p>
                  <div style="color:#cbd5e1">Дата обработки: %s<br>Количество героев: %d</div>
                  <table width="100%%" cellspacing="0" style="border-collapse:collapse;margin:20px 0;text-align:left;color:#f1f5f9;font-size:13px">
                    <thead style="background:#233148;color:#cbd5e1"><tr>
                      <th style="padding:8px 4px">ID</th><th style="padding:8px 4px">Герой</th>
                      <th style="padding:8px 4px">Дата выхода</th><th style="padding:8px 4px">Статус</th>
                    </tr></thead>
                    <tbody>%s</tbody>
                  </table>
                  <h2 style="font-size:18px;margin:20px 0 10px">Что проверить</h2>
                  %s
                  <p style="margin:24px 0"><a href="%s" style="display:inline-block;background:#ffda80;color:#111827;padding:12px 18px;font-weight:bold;text-decoration:none;border-radius:6px">Перейти к управлению героями</a></p>
                  <div style="border-top:1px solid #334155;padding-top:14px;color:#a6b5c9;font-size:12px">Это автоматическое уведомление GameOps Platform. Отвечать на него не нужно.</div>
                </div></body></html>
                """.formatted(PROCESSED_AT.format(event.createdAt()), event.heroes().size(), rows, tasks,
                escape(adminUrl.toASCIIString()));
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, StandardCharsets.UTF_8.name());
    }
}
