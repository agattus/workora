package com.workora.projects.repo;

import com.workora.projects.domain.ProjectAssignment;
import com.workora.projects.domain.ProjectMember;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    boolean existsByTenantIdAndProjectIdAndMembershipId(UUID tenantId, UUID projectId, UUID membershipId);

    Optional<ProjectMember> findByTenantIdAndProjectIdAndMembershipId(UUID tenantId, UUID projectId, UUID membershipId);

    List<ProjectMember> findByTenantIdAndProjectId(UUID tenantId, UUID projectId);

    List<ProjectMember> findByTenantIdAndMembershipId(UUID tenantId, UUID membershipId);

    long countByTenantIdAndProjectIdAndAssignment(UUID tenantId, UUID projectId, ProjectAssignment assignment);

    Optional<ProjectMember> findFirstByTenantIdAndProjectIdAndAssignmentAndMembershipIdNot(
            UUID tenantId, UUID projectId, ProjectAssignment assignment, UUID membershipId);
}
