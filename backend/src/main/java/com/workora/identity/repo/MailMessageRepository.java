package com.workora.identity.repo;

import com.workora.identity.domain.MailMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface MailMessageRepository extends JpaRepository<MailMessage, UUID> {

    List<MailMessage> findTop20ByStatusAndAttemptsLessThanOrderByCreatedAtAsc(String status, int attempts);
}
