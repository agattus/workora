package com.workora.company.service;

import com.workora.audit.AuditService;
import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.company.domain.Company;
import com.workora.company.dto.CompanyDtos;
import com.workora.company.repo.CompanyRepository;
import com.workora.tenant.TenantContext;
import com.workora.tenant.TenantRepository;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CompanyService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_JPEG_VALUE,
            "image/webp"
    );

    private final CompanyRepository companyRepository;
    private final TenantRepository tenantRepository;
    private final WorkoraProperties properties;
    private final AuditService auditService;
    private final Clock clock;

    public CompanyService(
            CompanyRepository companyRepository,
            TenantRepository tenantRepository,
            WorkoraProperties properties,
            AuditService auditService,
            Clock clock
    ) {
        this.companyRepository = companyRepository;
        this.tenantRepository = tenantRepository;
        this.properties = properties;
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
                blankToNull(request.addressLine1()),
                blankToNull(request.addressLine2()),
                blankToNull(request.city()),
                blankToNull(request.state()),
                blankToNull(request.postalCode()),
                blankToNull(request.country()),
                blankToNull(request.phone()),
                blankToNull(request.email()),
                blankToNull(request.website()),
                blankToNull(request.taxRegistrationNumber()),
                blankToNull(request.businessType()),
                request.financialYearStartMonth(),
                request.currency().trim().toUpperCase(Locale.ROOT),
                request.dateFormat().trim(),
                request.language().trim(),
                request.timezone().trim(),
                request.settings(),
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
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw ApiException.badRequest("INVALID_FILE_TYPE", "Logo must be a PNG, JPEG, or WebP image");
        }
        if (file.getSize() > 1_000_000) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "Logo must be 1 MB or smaller");
        }
        Company company = requireCompany();
        String extension = switch (contentType) {
            case MediaType.IMAGE_PNG_VALUE -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        Path dir = Path.of(properties.getStorage().getLocalDir(), company.getTenantId().toString());
        Path target = dir.resolve("logo." + extension);
        try {
            Files.createDirectories(dir);
            file.transferTo(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to store company logo", ex);
        }
        company.updateLogo(target.toString(), contentType, clock.instant());
        auditService.record("COMPANY_LOGO_UPDATED", "company", company.getId(), Map.of());
        return toResponse(company);
    }

    @Transactional(readOnly = true)
    public LogoFile loadLogo() {
        Company company = requireCompany();
        if (company.getLogoPath() == null) {
            throw ApiException.notFound("Company logo has not been uploaded");
        }
        Path path = Path.of(company.getLogoPath());
        if (!Files.exists(path)) {
            throw ApiException.notFound("Company logo file is missing");
        }
        try {
            return new LogoFile(Files.readAllBytes(path), company.getLogoContentType());
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read company logo", ex);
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

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    public record LogoFile(byte[] bytes, String contentType) {
    }

    public record ProfileField(String key, String label, boolean complete) {
    }
}
