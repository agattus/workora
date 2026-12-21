package com.workora.overview;

import com.workora.company.domain.Company;
import com.workora.company.service.CompanyService;
import com.workora.identity.domain.InvitationStatus;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.repo.InvitationRepository;
import com.workora.identity.repo.MembershipRepository;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OverviewService {

    private final CompanyService companyService;
    private final MembershipRepository membershipRepository;
    private final InvitationRepository invitationRepository;

    public OverviewService(
            CompanyService companyService,
            MembershipRepository membershipRepository,
            InvitationRepository invitationRepository
    ) {
        this.companyService = companyService;
        this.membershipRepository = membershipRepository;
        this.invitationRepository = invitationRepository;
    }

    @Transactional(readOnly = true)
    public OverviewResponse get() {
        UUID tenantId = TenantContext.requireTenantId();
        Company company = companyService.requireCompany();
        int completeness = companyService.completeness(company);
        return new OverviewResponse(
                company.getDisplayName(),
                membershipRepository.countByTenantIdAndStatus(tenantId, MembershipStatus.ACTIVE),
                invitationRepository.countByTenantIdAndStatus(tenantId, InvitationStatus.PENDING),
                completeness,
                completeness == 100
        );
    }
}
