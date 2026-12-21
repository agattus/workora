package com.workora.overview;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OverviewResponse(
        String companyName,
        long activeMembers,
        long pendingInvitations,
        int profileCompletenessPercent,
        boolean companyProfileComplete,
        List<IncompleteField> incompleteFields,
        List<OnboardingItem> onboarding,
        List<RecentActivity> recentActivity
) {
    public record IncompleteField(String key, String label) {
    }

    public record OnboardingItem(
            String id,
            String title,
            String description,
            boolean complete,
            String href
    ) {
    }

    public record RecentActivity(
            UUID id,
            String action,
            String summary,
            String actorName,
            String resourceType,
            Instant createdAt
    ) {
    }
}
