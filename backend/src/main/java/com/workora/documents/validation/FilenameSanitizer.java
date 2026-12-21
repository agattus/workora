package com.workora.documents.validation;

import com.workora.common.exception.ApiException;

public final class FilenameSanitizer {

    private FilenameSanitizer() {
    }

    public static String displayName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw ApiException.badRequest("INVALID_FILE_NAME", "Choose a file with a name");
        }
        String base = fileName.trim();
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        if (base.isBlank() || base.equals(".") || base.equals("..")) {
            throw ApiException.badRequest("INVALID_FILE_NAME", "The file name is not allowed");
        }
        StringBuilder cleaned = new StringBuilder(base.length());
        for (int i = 0; i < base.length(); i++) {
            char ch = base.charAt(i);
            if (ch < 32 || ch == 127) {
                throw ApiException.badRequest("INVALID_FILE_NAME", "The file name contains invalid characters");
            }
            cleaned.append(ch);
        }
        String value = cleaned.toString();
        if (value.length() > 255) {
            value = value.substring(value.length() - 255);
        }
        return value;
    }

    public static String extension(String fileName) {
        String base = displayName(fileName);
        int dot = base.lastIndexOf('.');
        if (dot <= 0 || dot == base.length() - 1) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This file type is not supported");
        }
        return base.substring(dot + 1).toLowerCase();
    }
}
