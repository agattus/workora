package com.workora.company.service;

import com.workora.audit.AuditService;
import com.workora.common.exception.ApiException;
import com.workora.company.domain.Company;
import com.workora.company.dto.CompanyDtos;
import com.workora.company.repo.CompanyRepository;
import com.workora.company.storage.LogoStorage;
import com.workora.tenant.TenantContext;
import com.workora.tenant.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final TenantRepository tenantRepository;
    private final LogoStorage logoStorage;
    private final AuditService auditService;
    private final Clock clock;

    public CompanyService(
            CompanyRepository companyRepository,
            TenantRepository tenantRepository,
            LogoStorage logoStorage,
            AuditService auditService,
            Clock clock
    ) {
        this.companyRepository = companyRepository;
        this.tenantRepository = tenantRepository;
        this.logoStorage = logoStorage;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CompanyDtos.CompanyResponse get() {
        return toResponse(requireCompany());
    }

    @Transactional
    public CompanyDtos.CompanyResponse update(CompanyDtos.UpdateCompanyRequest request) {
        Company company = requireCompany();
        if (request.version() != null && request.version() != company.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "Company profile was updated by someone else. Reload and try again.");
        }
        company.updateProfile(
                request.legalName().trim(),
                request.displayName().trim(),
                CompanyProfileValidator.blankToNull(request.addressLine1()),
                CompanyProfileValidator.blankToNull(request.addressLine2()),
                CompanyProfileValidator.blankToNull(request.city()),
                CompanyProfileValidator.blankToNull(request.state()),
                CompanyProfileValidator.blankToNull(request.postalCode()),
                CompanyProfileValidator.blankToNull(request.country()),
                CompanyProfileValidator.optionalPhone(request.phone()),
                CompanyProfileValidator.optionalEmail(request.email()),
                CompanyProfileValidator.optionalWebsite(request.website()),
                CompanyProfileValidator.blankToNull(request.taxRegistrationNumber()),
                CompanyProfileValidator.blankToNull(request.businessType()),
                request.financialYearStartMonth(),
                CompanyProfileValidator.currency(request.currency()),
                CompanyProfileValidator.dateFormat(request.dateFormat()),
                CompanyProfileValidator.language(request.language()),
                CompanyProfileValidator.timezone(request.timezone()),
                CompanySettingsSchema.normalize(request.settings(), company.getSettings()),
                clock.instant()
        );
        tenantRepository.findById(company.getTenantId()).ifPresent(tenant -> tenant.rename(company.getDisplayName(), clock.instant()));
        companyRepository.saveAndFlush(company);
        auditService.record("COMPANY_UPDATED", "company", company.getId(), Map.of());
        return toResponse(company);
    }

    @Transactional
    public CompanyDtos.CompanyResponse uploadLogo(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("FILE_REQUIRED", "Choose a logo file to upload");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read company logo", ex);
        }
        LogoImageValidator.DetectedImage detected = LogoImageValidator.detect(bytes);
        Company company = requireCompany();
        logoStorage.deleteTenantLogos(company.getTenantId());
        if (company.getLogoPath() != null) {
            logoStorage.delete(company.getLogoPath());
        }
        String objectKey = logoStorage.store(company.getTenantId(), detected.extension(), bytes, detected.contentType());
        company.updateLogo(objectKey, detected.contentType(), clock.instant());
        auditService.record("COMPANY_LOGO_UPDATED", "company", company.getId(), Map.of());
        return toResponse(company);
    }

    @Transactional
    public CompanyDtos.CompanyResponse removeLogo() {
        Company company = requireCompany();
        if (company.getLogoPath() == null) {
            throw ApiException.notFound("Company logo has not been uploaded");
        }
        logoStorage.deleteTenantLogos(company.getTenantId());
        logoStorage.delete(company.getLogoPath());
        company.clearLogo(clock.instant());
        auditService.record("COMPANY_LOGO_REMOVED", "company", company.getId(), Map.of());
        return toResponse(company);
    }

    @Transactional(readOnly = true)
    public LogoFile loadLogo() {
        Company company = requireCompany();
        if (company.getLogoPath() == null) {
            throw ApiException.notFound("Company logo has not been uploaded");
        }
        try {
            return new LogoFile(logoStorage.read(company.getLogoPath()), company.getLogoContentType());
        } catch (RuntimeException ex) {
            throw ApiException.notFound("Company logo file is missing");
        }
    }

    public int completeness(Company company) {
        List<ProfileField> fields = profileFields(company);
        long filled = fields.stream().filter(ProfileField::complete).count();
        return (int) Math.round((filled * 100.0) / fields.size());
    }

    public List<ProfileField> profileFields(Company company) {
        List<ProfileField> fields = new ArrayList<>();
        fields.add(field("legalName", "Legal name", notBlank(company.getLegalName())));
        fields.add(field("displayName", "Display name", notBlank(company.getDisplayName())));
        fields.add(field("addressLine1", "Address line 1", notBlank(company.getAddressLine1())));
        fields.add(field("city", "City", notBlank(company.getCity())));
        fields.add(field("state", "State", notBlank(company.getState())));
        fields.add(field("postalCode", "Postal code", notBlank(company.getPostalCode())));
        fields.add(field("country", "Country", notBlank(company.getCountry())));
        fields.add(field("contact", "Phone or email", notBlank(company.getPhone()) || notBlank(company.getEmail())));
        fields.add(field("taxRegistrationNumber", "Tax registration", notBlank(company.getTaxRegistrationNumber())));
        fields.add(field("businessType", "Business type", notBlank(company.getBusinessType())));
        fields.add(field("currency", "Currency", notBlank(company.getCurrency())));
        fields.add(field("timezone", "Timezone", notBlank(company.getTimezone())));
        fields.add(field("logo", "Company logo", company.getLogoPath() != null));
        return fields;
    }

    public List<ProfileField> incompleteFields(Company company) {
        return profileFields(company).stream().filter(field -> !field.complete()).toList();
    }

    public boolean companyProfileComplete(Company company) {
        return notBlank(company.getLegalName())
                && notBlank(company.getDisplayName())
                && notBlank(company.getAddressLine1())
                && notBlank(company.getCity())
                && notBlank(company.getCountry())
                && (notBlank(company.getPhone()) || notBlank(company.getEmail()))
                && notBlank(company.getTaxRegistrationNumber())
                && company.getLogoPath() != null;
    }

    public boolean businessDetailsComplete(Company company) {
        return notBlank(company.getBusinessType())
                && notBlank(company.getCurrency())
                && notBlank(company.getTimezone())
                && company.getFinancialYearStartMonth() >= 1
                && company.getFinancialYearStartMonth() <= 12;
    }

    public boolean accountSettingsComplete(Company company) {
        return notBlank(company.getDateFormat())
                && notBlank(company.getLanguage())
                && notBlank(company.getTimezone());
    }

    private ProfileField field(String key, String label, boolean complete) {
        return new ProfileField(key, label, complete);
    }

    public Company requireCompany() {
        UUID tenantId = TenantContext.requireTenantId();
        return companyRepository.findByTenantId(tenantId)
                .orElseThrow(() -> ApiException.notFound("Company profile not found"));
    }

    private CompanyDtos.CompanyResponse toResponse(Company company) {
        return new CompanyDtos.CompanyResponse(
                company.getId(),
                company.getTenantId(),
                company.getLegalName(),
                company.getDisplayName(),
                company.getLogoPath() != null,
                company.getAddressLine1(),
                company.getAddressLine2(),
                company.getCity(),
                company.getState(),
                company.getPostalCode(),
                company.getCountry(),
                company.getPhone(),
                company.getEmail(),
                company.getWebsite(),
                company.getTaxRegistrationNumber(),
                company.getBusinessType(),
                company.getFinancialYearStartMonth(),
                company.getCurrency(),
                company.getDateFormat(),
                company.getLanguage(),
                company.getTimezone(),
                company.getSettings(),
                company.getUpdatedAt(),
                company.getVersion()
        );
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    public record LogoFile(byte[] bytes, String contentType) {
    }

    public record ProfileField(String key, String label, boolean complete) {
    }
}
