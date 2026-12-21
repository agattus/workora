package com.workora.identity.repo;

import com.workora.identity.domain.Invitation;
import com.workora.identity.domain.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    Optional<Invitation> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Invitation> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    Optional<Invitation> findByTenantIdAndEmailIgnoreCaseAndStatus(UUID tenantId, String email, InvitationStatus status);

    long countByTenantIdAndStatus(UUID tenantId, InvitationStatus status);

    long countByTenantId(UUID tenantId);
}
