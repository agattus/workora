package com.workora.identity.repo;

import com.workora.identity.domain.Invitation;
import com.workora.identity.domain.InvitationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.tokenHash = :tokenHash")
    Optional<Invitation> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Invitation i set i.status = com.workora.identity.domain.InvitationStatus.EXPIRED, i.updatedAt = :now where i.status = com.workora.identity.domain.InvitationStatus.PENDING and i.expiresAt <= :now")
    int expirePending(@Param("now") Instant now);

    Optional<Invitation> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Invitation> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    Optional<Invitation> findByTenantIdAndEmailIgnoreCaseAndStatus(UUID tenantId, String email, InvitationStatus status);

    long countByTenantIdAndStatus(UUID tenantId, InvitationStatus status);

    long countByTenantId(UUID tenantId);
}
