package com.workora.overview;

public record OverviewResponse(
        String companyName,
        long activeMembers,
        long pendingInvitations,
        int profileCompletenessPercent,
        boolean companyProfileComplete
) {
}
