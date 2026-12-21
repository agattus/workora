package com.workora.company.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class CompanyDtos {

    private CompanyDtos() {
    }

    public record CompanyResponse(
            UUID id,
            UUID tenantId,
            String legalName,
            String displayName,
            boolean hasLogo,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String phone,
            String email,
            String website,
            String taxRegistrationNumber,
            String businessType,
            int financialYearStartMonth,
            String currency,
            String dateFormat,
            String language,
            String timezone,
            Map<String, Object> settings,
            Instant updatedAt,
            long version
    ) {
    }

    public record UpdateCompanyRequest(
            @NotBlank @Size(max = 200) String legalName,
            @NotBlank @Size(max = 200) String displayName,
            @Size(max = 200) String addressLine1,
            @Size(max = 200) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 32) String postalCode,
            @Size(max = 100) String country,
            @Size(max = 50) String phone,
            @Email @Size(max = 320) String email,
            @Size(max = 200) String website,
            @Size(max = 100) String taxRegistrationNumber,
            @Size(max = 100) String businessType,
            @Min(1) @Max(12) int financialYearStartMonth,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotBlank @Size(max = 32) String dateFormat,
            @NotBlank @Size(max = 16) String language,
            @NotBlank @Size(max = 64) String timezone,
            Map<String, Object> settings,
            Long version
    ) {
    }
}
