package com.workora.company.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "companies")
public class Company {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    @Column(name = "logo_content_type", length = 100)
    private String logoContentType;

    @Column(name = "logo_path", length = 500)
    private String logoPath;

    @Column(name = "address_line1", length = 200)
    private String addressLine1;

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(name = "postal_code", length = 32)
    private String postalCode;

    @Column(length = 100)
    private String country;

    @Column(length = 50)
    private String phone;

    @Column(length = 320)
    private String email;

    @Column(length = 200)
    private String website;

    @Column(name = "tax_registration_number", length = 100)
    private String taxRegistrationNumber;

    @Column(name = "business_type", length = 100)
    private String businessType;

    @Column(name = "financial_year_start_month", nullable = false)
    private int financialYearStartMonth;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "date_format", nullable = false, length = 32)
    private String dateFormat;

    @Column(nullable = false, length = 16)
    private String language;

    @Column(nullable = false, length = 64)
    private String timezone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> settings = new HashMap<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Company() {
    }

    public Company(UUID id, UUID tenantId, String legalName, String displayName, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.legalName = legalName;
        this.displayName = displayName;
        this.financialYearStartMonth = 4;
        this.currency = "INR";
        this.dateFormat = "DD/MM/YYYY";
        this.language = "en";
        this.timezone = "Asia/Kolkata";
        this.settings = new HashMap<>();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getLogoContentType() {
        return logoContentType;
    }

    public String getLogoPath() {
        return logoPath;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getCountry() {
        return country;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getWebsite() {
        return website;
    }

    public String getTaxRegistrationNumber() {
        return taxRegistrationNumber;
    }

    public String getBusinessType() {
        return businessType;
    }

    public int getFinancialYearStartMonth() {
        return financialYearStartMonth;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDateFormat() {
        return dateFormat;
    }

    public String getLanguage() {
        return language;
    }

    public String getTimezone() {
        return timezone;
    }

    public Map<String, Object> getSettings() {
        return settings;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public void updateProfile(
            String legalName,
            String displayName,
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
            Instant now
    ) {
        this.legalName = legalName;
        this.displayName = displayName;
        this.addressLine1 = addressLine1;
        this.addressLine2 = addressLine2;
        this.city = city;
        this.state = state;
        this.postalCode = postalCode;
        this.country = country;
        this.phone = phone;
        this.email = email;
        this.website = website;
        this.taxRegistrationNumber = taxRegistrationNumber;
        this.businessType = businessType;
        this.financialYearStartMonth = financialYearStartMonth;
        this.currency = currency;
        this.dateFormat = dateFormat;
        this.language = language;
        this.timezone = timezone;
        this.settings = settings == null ? new HashMap<>() : new HashMap<>(settings);
        this.updatedAt = now;
    }

    public void updateLogo(String logoPath, String logoContentType, Instant now) {
        this.logoPath = logoPath;
        this.logoContentType = logoContentType;
        this.updatedAt = now;
    }

    public void clearLogo(Instant now) {
        this.logoPath = null;
        this.logoContentType = null;
        this.updatedAt = now;
    }
}
