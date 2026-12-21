package com.workora.identity.repo;

import com.workora.identity.domain.Membership;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.domain.RoleCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    Optional<Membership> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Membership> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    List<Membership> findByUserIdAndStatus(UUID userId, MembershipStatus status);

    @EntityGraph(attributePaths = {"user", "role"})
    Page<Membership> findByTenantId(UUID tenantId, Pageable pageable);

    long countByTenantIdAndStatus(UUID tenantId, MembershipStatus status);

    @Query("select count(m) from Membership m where m.tenantId = :tenantId and m.status = 'ACTIVE' and m.role.code = :role")
    long countActiveByTenantAndRole(@Param("tenantId") UUID tenantId, @Param("role") RoleCode role);

    @Query("""
            select m from Membership m
            join fetch m.user
            join fetch m.role
            where m.id = :id
            """)
    Optional<Membership> findWithUserAndRole(@Param("id") UUID id);
}
