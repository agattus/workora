package com.workora.company.service;

import com.workora.common.exception.ApiException;
import org.springframework.http.MediaType;

public final class LogoImageValidator {

    public static final int MAX_BYTES = 1_000_000;

    private LogoImageValidator() {
    }

    public static DetectedImage detect(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.badRequest("FILE_REQUIRED", "Choose a logo file to upload");
        }
        if (bytes.length > MAX_BYTES) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "Logo must be 1 MB or smaller");
        }
        if (isPng(bytes)) {
            return new DetectedImage(MediaType.IMAGE_PNG_VALUE, "png");
        }
        if (isJpeg(bytes)) {
            return new DetectedImage(MediaType.IMAGE_JPEG_VALUE, "jpg");
        }
        if (isWebp(bytes)) {
            return new DetectedImage("image/webp", "webp");
        }
        throw ApiException.badRequest("INVALID_FILE_TYPE", "Logo must be a PNG, JPEG, or WebP image");
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && bytes[0] == (byte) 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && bytes[0] == (byte) 0xFF
                && bytes[1] == (byte) 0xD8
                && bytes[2] == (byte) 0xFF;
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'E'
                && bytes[10] == 'B'
                && bytes[11] == 'P';
    }

    public record DetectedImage(String contentType, String extension) {
    }
}
