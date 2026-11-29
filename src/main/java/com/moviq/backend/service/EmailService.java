/*
 * Copyright (c) 2026 IANEL Technologies. All rights reserved.
 * Designed and developed by IANEL Technologies.
 */
package com.moviq.backend.service;

import com.moviq.backend.config.AppProperties;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/** Sends mail through the configured SMTP relay (Brevo by default). Without a password, mail is skipped. */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final MailProperties mailProperties;
    private final AppProperties props;

    public boolean configured() {
        return mailSender.getIfAvailable() != null && mailProperties.getPassword() != null
                && !mailProperties.getPassword().isBlank();
    }

    @Async
    public void send(String to, String subject, String htmlBody) {
        if (to == null || to.isBlank()) {
            return;
        }
        if (!configured()) {
            log.info("Mail not configured; skipped '{}' to {}", subject, to);
            return;
        }
        try {
            JavaMailSender sender = mailSender.getObject();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(props.mail().from(), props.mail().fromName(), StandardCharsets.UTF_8.name()));
            helper.setTo(to);
            if (props.mail().alwaysCc() != null && !props.mail().alwaysCc().isBlank()) {
                helper.setCc(props.mail().alwaysCc().split("\\s*,\\s*"));
            }
            helper.setSubject(subject);
            helper.setText(wrap(subject, htmlBody), true);
            sender.send(message);
            log.info("Mail '{}' sent to {}", subject, to);
        } catch (Exception e) {
            log.warn("Mail '{}' to {} failed: {}", subject, to, e.getMessage());
        }
    }

    private String wrap(String title, String body) {
        return """
                <div style="font-family:Segoe UI,Arial,sans-serif;max-width:600px;margin:auto;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden">
                  <div style="background:#0b1f4d;color:#fff;padding:16px 24px;font-size:18px;font-weight:600">%s</div>
                  <div style="padding:24px;color:#1e293b;font-size:14px;line-height:1.6">%s</div>
                  <div style="padding:12px 24px;background:#f1f5f9;color:#64748b;font-size:12px">%s</div>
                </div>
                """.formatted(escape(title), body, escape(props.mail().fromName()));
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
