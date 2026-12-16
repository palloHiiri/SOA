package com.fuzis.railbooking.notification.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

class NotificationMailServiceTest {
    @Test
    void sendsOneEmailWithStableMessageIdAndPdfAttachment() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);

        UUID orderId = UUID.fromString("7d9e84d2-9119-4c84-9cb2-5c9e1e46a101");
        byte[] pdf = "%PDF-1.7\nrailway ticket".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        NotificationMailService service = new NotificationMailService(mailSender, "tickets@railbooking.local");
        service.send(orderId, "passenger@example.test", "order-" + orderId + "-tickets.pdf", pdf);
        ArgumentCaptor<MimeMessage> messageCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(messageCaptor.capture());
        MimeMessage sentMessage = messageCaptor.getValue();
        sentMessage.saveChanges();

        assertEquals("<railbooking-order-" + orderId + "@railbooking.local>", sentMessage.getHeader("Message-ID")[0]);
        sentMessage.saveChanges();
        assertEquals("<railbooking-order-" + orderId + "@railbooking.local>", sentMessage.getHeader("Message-ID")[0]);
        assertEquals("tickets@railbooking.local", ((InternetAddress) sentMessage.getFrom()[0]).getAddress());
        assertEquals("passenger@example.test", ((InternetAddress) sentMessage.getRecipients(Message.RecipientType.TO)[0]).getAddress());
        assertTrue(sentMessage.getSubject().contains(orderId.toString()));

        Multipart multipart = (Multipart) sentMessage.getContent();
        assertEquals(2, multipart.getCount());
        assertTrue(multipart.getBodyPart(0).getContent().toString().contains(orderId.toString()));
        var attachment = multipart.getBodyPart(1);
        assertEquals("order-" + orderId + "-tickets.pdf", attachment.getFileName());
        assertTrue(attachment.getContentType().toLowerCase().startsWith("application/pdf"));
        try (var input = attachment.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            input.transferTo(output);
            assertArrayEquals(pdf, output.toByteArray());
        }
    }

    @Test
    void propagatesSmtpFailuresSoTheInboxWorkerCanRetry() throws Exception {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        doThrow(new MailSendException("SMTP is temporarily unavailable")).when(mailSender).send(any(MimeMessage.class));

        NotificationMailService service = new NotificationMailService(mailSender, "tickets@railbooking.local");
        UUID orderId = UUID.fromString("7d9e84d2-9119-4c84-9cb2-5c9e1e46a101");
        byte[] pdf = "%PDF-1.7\nticket".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        assertThrows(MailSendException.class, () -> service.send(
            orderId, "passenger@example.test", "order-" + orderId + "-tickets.pdf", pdf));
        verify(mailSender).send(any(MimeMessage.class));
    }
}
