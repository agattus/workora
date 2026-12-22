package com.workora.common.money;

import com.workora.common.exception.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyStrings {

    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final int SCALE = 2;

    private MoneyStrings() {
    }

    public static BigDecimal parse(String value, String field) {
        if (value == null || !value.matches("\\d{1,16}(\\.\\d{1,2})?")) {
            throw ApiException.badRequest("VALIDATION_ERROR", field + " must be a non-negative amount with up to 2 decimal places");
        }
        return new BigDecimal(value).setScale(SCALE, ROUNDING);
    }

    public static BigDecimal parseOptional(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return parse(value.trim(), field);
    }

    public static String format(BigDecimal value) {
        return value.setScale(SCALE, ROUNDING).toPlainString();
    }

    public static String formatOptional(BigDecimal value) {
        return value == null ? null : format(value);
    }

    public static String currency(String value) {
        if (value == null || !value.matches("[A-Za-z]{3}")) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Currency must be a 3-letter ISO code");
        }
        return value.toUpperCase();
    }
}
