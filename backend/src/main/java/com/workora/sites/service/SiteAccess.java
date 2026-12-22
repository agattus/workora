package com.workora.sites.service;

import com.workora.common.exception.ApiException;
import com.workora.projects.domain.Project;
import com.workora.projects.domain.ProjectStatus;
import com.workora.projects.service.ProjectAccess;
import com.workora.sites.domain.Site;
import com.workora.sites.repo.SiteRepository;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;

@Service
public class SiteAccess {

    private static final Set<ProjectStatus> OPEN_PROJECTS = Set.of(
            ProjectStatus.DRAFT, ProjectStatus.ACTIVE, ProjectStatus.ON_HOLD);

    private final SiteRepository siteRepository;
    private final ProjectAccess projectAccess;
    private final SiteRowLockGate siteRowLockGate;

    public SiteAccess(SiteRepository siteRepository, ProjectAccess projectAccess, SiteRowLockGate siteRowLockGate) {
        this.siteRepository = siteRepository;
        this.projectAccess = projectAccess;
        this.siteRowLockGate = siteRowLockGate;
    }

    public Project requireAccessibleProject(UUID projectId) {
        return projectAccess.requireProject(projectId);
    }

    public Project requireLockedOpenProject(UUID projectId) {
        Project project = projectAccess.requireLockedProject(projectId);
        if (!OPEN_PROJECTS.contains(project.getStatus())) {
            throw ApiException.conflict("PROJECT_NOT_OPEN", "New sites can only be added on an open project");
        }
        return project;
    }

    public Site requireSite(UUID siteId) {
        return requireSite(siteId, false);
    }

    public Site requireLockedSite(UUID siteId) {
        return requireSite(siteId, true);
    }

    private Site requireSite(UUID siteId, boolean lock) {
        UUID tenantId = TenantContext.requireTenantId();
        Site site = (lock
                ? siteRepository.lockByIdAndTenantId(siteId, tenantId)
                : siteRepository.findByIdAndTenantId(siteId, tenantId))
                .orElseThrow(() -> ApiException.notFound("Site not found"));
        if (lock) {
            siteRowLockGate.afterAcquired(site.getId());
        }
        projectAccess.requireProject(site.getProjectId());
        return site;
    }

    public boolean seesAllProjects() {
        return projectAccess.seesAllProjects();
    }
}
