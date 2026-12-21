package com.workora.common.api;

import java.util.List;

public record ApiError(String code, String message, List<FieldError> fields) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, List.of());
    }

    public record FieldError(String field, String message) {
    }
}
