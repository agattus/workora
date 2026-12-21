package com.workora.overview;

import com.workora.audit.AuditLog;
import com.workora.audit.AuditLogRepository;
import com.workora.company.domain.Company;
import com.workora.company.service.CompanyService;
import com.workora.identity.domain.InvitationStatus;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.repo.InvitationRepository;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OverviewService {

    private static final int RECENT_ACTIVITY_LIMIT = 8;

    private final CompanyService companyService;
    private final MembershipRepository membershipRepository;
    private final InvitationRepository invitationRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserAccountRepository userAccountRepository;

    public OverviewService(
            CompanyService companyService,
            MembershipRepository membershipRepository,
            InvitationRepository invitationRepository,
            AuditLogRepository auditLogRepository,
            UserAccountRepository userAccountRepository
    ) {
        this.companyService = companyService;
        this.membershipRepository = membershipRepository;
        this.invitationRepository = invitationRepository;
        this.auditLogRepository = auditLogRepository;
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional(readOnly = true)
    public OverviewResponse get() {
        UUID tenantId = TenantContext.requireTenantId();
        Company company = companyService.requireCompany();
        int completeness = companyService.completeness(company);
        long activeMembers = membershipRepository.countByTenantIdAndStatus(tenantId, MembershipStatus.ACTIVE);
        long pendingInvitations = invitationRepository.countByTenantIdAndStatus(tenantId, InvitationStatus.PENDING);
        long invitationCount = invitationRepository.countByTenantId(tenantId);
        boolean settingsSaved = auditLogRepository.existsByTenantIdAndAction(tenantId, "COMPANY_UPDATED")
                || auditLogRepository.existsByTenantIdAndAction(tenantId, "COMPANY_LOGO_UPDATED");

        List<OverviewResponse.IncompleteField> incompleteFields = companyService.incompleteFields(company).stream()
                .map(field -> new OverviewResponse.IncompleteField(field.key(), field.label()))
                .toList();

        List<OverviewResponse.OnboardingItem> onboarding = List.of(
                item(
                        "complete_company_profile",
                        "Complete company profile",
                        "Add the legal address, contact details, tax registration, and logo.",
                        companyService.companyProfileComplete(company),
                        "/app/settings/company"
                ),
                item(
                        "configure_business_details",
                        "Configure business details",
                        "Set the business type, currency, financial year, and timezone.",
                        companyService.businessDetailsComplete(company),
                        "/app/settings/company"
                ),
                item(
                        "manage_team_members",
                        "Manage team members",
                        "Review the people who can access this company workspace.",
                        activeMembers >= 1,
                        "/app/settings/users"
                ),
                item(
                        "send_invitations",
                        "Send invitations",
                        "Invite teammates so they can join this company.",
                        invitationCount > 0,
                        "/app/settings/users"
                ),
                item(
                        "configure_account_settings",
                        "Configure account settings",
                        "Save date format, language, and timezone for this company.",
                        companyService.accountSettingsComplete(company) && settingsSaved,
                        "/app/settings/company"
                )
        );

        return new OverviewResponse(
                company.getDisplayName(),
                activeMembers,
                pendingInvitations,
                completeness,
                completeness == 100,
                incompleteFields,
                onboarding,
                recentActivity(tenantId)
        );
    }

    private List<OverviewResponse.RecentActivity> recentActivity(UUID tenantId) {
        List<AuditLog> logs = auditLogRepository.findByTenantId(
                tenantId,
                PageRequest.of(0, 40, Sort.by(Sort.Direction.DESC, "createdAt"))
        ).getContent().stream()
                .filter(log -> !"LOGIN_SUCCEEDED".equals(log.getAction()))
                .limit(RECENT_ACTIVITY_LIMIT)
                .toList();
        Set<UUID> actorIds = logs.stream()
                .map(AuditLog::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, UserAccount> actors = userAccountRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        return logs.stream()
                .map(log -> new OverviewResponse.RecentActivity(
                        log.getId(),
                        log.getAction(),
                        summarize(log.getAction()),
                        actorName(actors.get(log.getActorUserId())),
                        log.getResourceType(),
                        log.getCreatedAt()
                ))
                .toList();
    }

    private OverviewResponse.OnboardingItem item(
            String id,
            String title,
            String description,
            boolean complete,
            String href
    ) {
        return new OverviewResponse.OnboardingItem(id, title, description, complete, href);
    }

    private String actorName(UserAccount user) {
        return user == null ? "System" : user.getFullName();
    }

    private String summarize(String action) {
        return switch (action) {
            case "COMPANY_BOOTSTRAPPED" -> "Company workspace created";
            case "LOGIN_SUCCEEDED" -> "Signed in";
            case "COMPANY_UPDATED" -> "Company profile updated";
            case "COMPANY_LOGO_UPDATED" -> "Company logo updated";
            case "MEMBER_INVITED" -> "Team invitation sent";
            case "INVITATION_REVOKED" -> "Invitation revoked";
            case "INVITATION_ACCEPTED" -> "Invitation accepted";
            case "MEMBER_ROLE_CHANGED" -> "Member role changed";
            case "MEMBER_DEACTIVATED" -> "Member deactivated";
            case "MEMBER_ACTIVATED" -> "Member activated";
            default -> action.replace('_', ' ').toLowerCase();
        };
    }
}
