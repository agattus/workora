package com.workora.company.service;

import com.workora.common.exception.ApiException;

import java.net.URI;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class CompanyProfileValidator {

    public static final Set<String> DATE_FORMATS = Set.of("DD/MM/YYYY", "MM/DD/YYYY", "YYYY-MM-DD");
    public static final Set<String> LANGUAGES = Set.of("en", "hi");

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9()\\-\\s]{7,50}$");

    private CompanyProfileValidator() {
    }

    public static String optionalEmail(String value) {
        String trimmed = blankToNull(value);
        if (trimmed == null) {
            return null;
        }
        if (!EMAIL.matcher(trimmed).matches()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid email");
        }
        return trimmed;
    }

    public static String optionalPhone(String value) {
        String trimmed = blankToNull(value);
        if (trimmed == null) {
            return null;
        }
        String digits = trimmed.replaceAll("\\D", "");
        if (!PHONE.matcher(trimmed).matches() || digits.length() < 7 || digits.length() > 15) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid phone number");
        }
        return trimmed;
    }

    public static String optionalWebsite(String value) {
        String trimmed = blankToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!Set.of("http", "https").contains(scheme) || uri.getHost() == null || uri.getHost().isBlank()) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid website URL");
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Enter a valid website URL");
        }
    }

    public static String currency(String value) {
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        try {
            Currency.getInstance(code);
            return code;
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Use a supported ISO 4217 currency code");
        }
    }

    public static String timezone(String value) {
        String zone = value == null ? "" : value.trim();
        try {
            ZoneId.of(zone);
            if (!ZoneId.getAvailableZoneIds().contains(zone)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Use a supported timezone identifier");
            }
            return zone;
        } catch (DateTimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Use a supported timezone identifier");
        }
    }

    public static String dateFormat(String value) {
        String format = value == null ? "" : value.trim();
        if (!DATE_FORMATS.contains(format)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Use a supported date format");
        }
        return format;
    }

    public static String language(String value) {
        String language = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!LANGUAGES.contains(language)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Use a supported language");
        }
        return language;
    }

    public static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
