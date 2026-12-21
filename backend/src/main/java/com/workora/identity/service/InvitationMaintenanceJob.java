package com.workora.identity.service;

import com.workora.identity.repo.InvitationRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Component
@ConditionalOnProperty(name = "spring.task.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class InvitationMaintenanceJob {

    private final InvitationRepository invitationRepository;
    private final MailDeliveryService mailDeliveryService;
    private final Clock clock;

    public InvitationMaintenanceJob(
            InvitationRepository invitationRepository,
            MailDeliveryService mailDeliveryService,
            Clock clock
    ) {
        this.invitationRepository = invitationRepository;
        this.mailDeliveryService = mailDeliveryService;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void expireAndRetry() {
        invitationRepository.expirePending(clock.instant());
        mailDeliveryService.retryFailed();
    }
}
