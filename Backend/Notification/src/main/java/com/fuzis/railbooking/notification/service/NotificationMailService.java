package com.fuzis.railbooking.notification.service;

import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
public class NotificationMailService {
    private final JavaMailSender mailSender;
    private final String from;

    public NotificationMailService(JavaMailSender mailSender, @Value("${notification.mail.from}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public void send(UUID orderId, String recipient, String fileName, byte[] pdf) throws Exception {
        String messageId = "<railbooking-order-" + orderId + "@railbooking.local>";
        MimeMessage message = new StableMessageIdMimeMessage(
            Session.getInstance(new Properties()), messageId);
        MimeMessageHelper helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED, StandardCharsets.UTF_8.name());
        helper.setFrom(from);
        helper.setTo(recipient);
        helper.setSubject("Железнодорожные билеты — заказ " + orderId);
        helper.setText("Здравствуйте!\n\nВо вложении находятся билеты по заказу " + orderId
            + ". В одном PDF собраны все билеты заказа.\n\nСпасибо, что воспользовались нашим сервисом.", false);
        helper.addAttachment(fileName, new ByteArrayResource(pdf), "application/pdf");
        mailSender.send(message);
    }

    private static final class StableMessageIdMimeMessage extends MimeMessage {
        private final String messageId;

        private StableMessageIdMimeMessage(Session session, String messageId) {
            super(session);
            this.messageId = messageId;
        }

        @Override
        protected void updateMessageID() throws MessagingException {
            setHeader("Message-ID", messageId);
        }
    }
}
