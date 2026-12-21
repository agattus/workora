package com.workora.documents.validation;

import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class DocumentFileValidator {

    public static final String PDF = "application/pdf";
    public static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String XLS = "application/vnd.ms-excel";
    public static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    public static final String DOC = "application/msword";
    public static final String JPEG = MediaType.IMAGE_JPEG_VALUE;
    public static final String PNG = MediaType.IMAGE_PNG_VALUE;

    private final WorkoraProperties properties;

    public DocumentFileValidator(WorkoraProperties properties) {
        this.properties = properties;
    }

    public DetectedFile validate(String originalFilename, String declaredType, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.badRequest("FILE_REQUIRED", "Choose a file to upload");
        }
        if (bytes.length > properties.getDocuments().getMaxBytes()) {
            throw ApiException.badRequest("FILE_TOO_LARGE", "This file is larger than the allowed upload size");
        }
        String displayName = FilenameSanitizer.displayName(originalFilename);
        String extension = FilenameSanitizer.extension(displayName);
        Set<String> allowed = allowedExtensions();
        if (!allowed.contains(extension)) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This file type is not supported");
        }
        DetectedFile detected = detect(bytes, extension);
        if (!declaredTypeAllowed(declaredType, detected.contentType())) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "The file type does not match the file contents");
        }
        return new DetectedFile(displayName, detected.contentType(), extension, bytes.length);
    }

    public Set<String> allowedExtensions() {
        return Arrays.stream(properties.getDocuments().getAllowedExtensions().split(","))
                .map(item -> item.trim().toLowerCase(Locale.ROOT))
                .filter(item -> !item.isBlank())
                .collect(Collectors.toSet());
    }

    private DetectedFile detect(byte[] bytes, String extension) {
        return switch (extension) {
            case "pdf" -> require(isPdf(bytes), PDF, extension);
            case "png" -> require(isPng(bytes), PNG, extension);
            case "jpg", "jpeg" -> require(isJpeg(bytes), JPEG, extension);
            case "xlsx" -> requireOffice(bytes, OfficeArchiveInspector.Kind.XLSX, XLSX, extension);
            case "docx" -> requireOffice(bytes, OfficeArchiveInspector.Kind.DOCX, DOCX, extension);
            case "xls" -> require(isOle(bytes) && !OfficeArchiveInspector.isZip(bytes), XLS, extension);
            case "doc" -> require(isOle(bytes) && !OfficeArchiveInspector.isZip(bytes), DOC, extension);
            default -> throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This file type is not supported");
        };
    }

    private DetectedFile requireOffice(byte[] bytes, OfficeArchiveInspector.Kind expected, String mime, String extension) {
        OfficeArchiveInspector inspector = new OfficeArchiveInspector(
                properties.getDocuments().getMaxZipEntries(),
                properties.getDocuments().getMaxZipUncompressedBytes());
        if (inspector.inspect(bytes) != expected) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "The file type does not match the file contents");
        }
        return new DetectedFile("", mime, extension, bytes.length);
    }

    private DetectedFile require(boolean matches, String mime, String extension) {
        if (!matches) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "The file type does not match the file contents");
        }
        return new DetectedFile("", mime, extension, 0);
    }

    private boolean declaredTypeAllowed(String declaredType, String detected) {
        if (declaredType == null || declaredType.isBlank() || declaredType.equalsIgnoreCase(MediaType.APPLICATION_OCTET_STREAM_VALUE)) {
            return true;
        }
        String normalized = declaredType.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (normalized.equals(detected)) {
            return true;
        }
        return (detected.equals(JPEG) && (normalized.equals("image/jpg") || normalized.equals("image/pjpeg")))
                || (detected.equals(DOC) && normalized.equals("application/vnd.ms-word"))
                || (detected.equals(XLS) && normalized.equals("application/vnd.ms-excel"));
    }

    private static boolean isPdf(byte[] bytes) {
        return bytes.length >= 4
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F';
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

    private static boolean isOle(byte[] bytes) {
        return bytes.length >= 8
                && bytes[0] == (byte) 0xD0
                && bytes[1] == (byte) 0xCF
                && bytes[2] == 0x11
                && bytes[3] == (byte) 0xE0
                && bytes[4] == (byte) 0xA1
                && bytes[5] == (byte) 0xB1
                && bytes[6] == 0x1A
                && bytes[7] == (byte) 0xE1;
    }

    public record DetectedFile(String displayName, String contentType, String extension, long sizeBytes) {
    }
}
