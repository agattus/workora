package com.workora.identity.service;

import com.workora.common.config.WorkoraProperties;
import com.workora.identity.domain.MailMessage;
import com.workora.identity.repo.InvitationRepository;
import com.workora.identity.repo.MailMessageRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

@Service
public class MailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(MailDeliveryService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final WorkoraProperties properties;
    private final MailOutboxService mailOutboxService;
    private final MailMessageRepository mailMessageRepository;
    private final InvitationRepository invitationRepository;
    private final Clock clock;

    public MailDeliveryService(
            WorkoraProperties properties,
            MailOutboxService mailOutboxService,
            MailMessageRepository mailMessageRepository,
            InvitationRepository invitationRepository,
            Clock clock
    ) {
        this.properties = properties;
        this.mailOutboxService = mailOutboxService;
        this.mailMessageRepository = mailMessageRepository;
        this.invitationRepository = invitationRepository;
        this.clock = clock;
    }

    public boolean smtpConfigured() {
        WorkoraProperties.Mail.Smtp smtp = properties.getMail().getSmtp();
        return "smtp".equalsIgnoreCase(properties.getMail().getProvider())
                && smtp.getHost() != null && !smtp.getHost().isBlank()
                && smtp.getFrom() != null && !smtp.getFrom().isBlank();
    }

    public boolean outboxEnabled() {
        return "outbox".equalsIgnoreCase(properties.getMail().getProvider());
    }

    @Transactional
    public DeliveryResult deliver(UUID tenantId, UUID invitationId, String to, String subject, String body) {
        Instant now = clock.instant();
        MailMessage message = mailMessageRepository.save(new MailMessage(
                UUID.randomUUID(), tenantId, invitationId, to, subject, body, now));
        return attempt(message, now);
    }

    @Transactional
    public void retryFailed() {
        Instant now = clock.instant();
        List<MailMessage> failed = mailMessageRepository.findTop20ByStatusAndAttemptsLessThanOrderByCreatedAtAsc("FAILED", MAX_ATTEMPTS);
        for (MailMessage message : failed) {
            attempt(message, now);
        }
    }

    private DeliveryResult attempt(MailMessage message, Instant now) {
        try {
            if (smtpConfigured()) {
                sendSmtp(message.getRecipient(), message.getSubject(), message.getBody());
                message.mark("SENT", null, now);
                updateInvitation(message, "SENT", null, now);
                return new DeliveryResult("SENT", "Invitation email sent.");
            }
            if (outboxEnabled()) {
                mailOutboxService.write(message.getRecipient(), message.getSubject(), message.getBody());
                message.mark("OUTBOX", null, now);
                updateInvitation(message, "OUTBOX", null, now);
                return new DeliveryResult("OUTBOX", "Invitation saved to the local mail outbox. It was not emailed.");
            }
            message.mark("NOT_CONFIGURED", "SMTP is not configured", now);
            updateInvitation(message, "NOT_CONFIGURED", "SMTP is not configured", now);
            return new DeliveryResult("NOT_CONFIGURED", "Production invitations cannot be delivered because SMTP is not configured.");
        } catch (Exception ex) {
            String error = ex.getMessage() == null ? "Mail delivery failed" : ex.getMessage();
            if (error.length() > 500) {
                error = error.substring(0, 500);
            }
            message.mark("FAILED", error, now);
            updateInvitation(message, "FAILED", error, now);
            log.warn("Mail delivery failed for recipient domain {}", domainOf(message.getRecipient()));
            return new DeliveryResult("FAILED", "Invitation was created, but email delivery failed and will be retried.");
        }
    }

    private void updateInvitation(MailMessage message, String status, String error, Instant now) {
        if (message.getInvitationId() == null) {
            return;
        }
        invitationRepository.findById(message.getInvitationId()).ifPresent(invitation -> invitation.recordDelivery(status, error, now));
    }

    private void sendSmtp(String to, String subject, String body) throws Exception {
        WorkoraProperties.Mail.Smtp smtp = properties.getMail().getSmtp();
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(smtp.getHost());
        sender.setPort(smtp.getPort());
        if (smtp.getUsername() != null && !smtp.getUsername().isBlank()) {
            sender.setUsername(smtp.getUsername());
            sender.setPassword(smtp.getPassword());
        }
        Properties props = sender.getJavaMailProperties();
        props.put("mail.smtp.auth", String.valueOf(smtp.getUsername() != null && !smtp.getUsername().isBlank()));
        props.put("mail.smtp.starttls.enable", String.valueOf(smtp.isStarttls()));
        MimeMessage mimeMessage = sender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, false);
        helper.setFrom(smtp.getFrom());
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(body);
        sender.send(mimeMessage);
    }

    private String domainOf(String email) {
        int at = email.indexOf('@');
        return at < 0 ? "unknown" : email.substring(at + 1);
    }

    public record DeliveryResult(String status, String message) {
    }
}
