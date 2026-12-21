package com.workora.identity.service;

import com.workora.common.config.WorkoraProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;

/**
 * Local mail adapter. Phase 0 does not send SMTP mail. Messages are written to a
 * documented outbox directory so invitation and reset flows remain honest.
 */
@Service
public class MailOutboxService {

    private static final Logger log = LoggerFactory.getLogger(MailOutboxService.class);

    private final WorkoraProperties properties;
    private final Clock clock;

    public MailOutboxService(WorkoraProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void write(String to, String subject, String body) {
        try {
            Path dir = Path.of(properties.getMail().getOutboxDir());
            Files.createDirectories(dir);
            String filename = Instant.now(clock).toEpochMilli() + "-" + to.replaceAll("[^a-zA-Z0-9._-]", "_") + ".txt";
            String content = "To: " + to + System.lineSeparator()
                    + "Subject: " + subject + System.lineSeparator()
                    + System.lineSeparator()
                    + body + System.lineSeparator();
            Files.writeString(dir.resolve(filename), content, StandardCharsets.UTF_8);
            log.info("Wrote outbound mail to local outbox for recipient domain {}", domainOf(to));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to write mail outbox", ex);
        }
    }

    private String domainOf(String email) {
        int at = email.indexOf('@');
        return at < 0 ? "unknown" : email.substring(at + 1);
    }
}
