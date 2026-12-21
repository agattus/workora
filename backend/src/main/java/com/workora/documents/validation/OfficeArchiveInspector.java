package com.workora.documents.validation;

import com.workora.common.exception.ApiException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

public final class OfficeArchiveInspector {

    private final int maxEntries;
    private final long maxUncompressedBytes;

    public OfficeArchiveInspector(int maxEntries, long maxUncompressedBytes) {
        this.maxEntries = maxEntries;
        this.maxUncompressedBytes = maxUncompressedBytes;
    }

    public Kind inspect(byte[] bytes) {
        if (!isZip(bytes)) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file is not a valid document archive");
        }
        String contentTypes = null;
        int entries = 0;
        long uncompressed = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries++;
                if (entries > maxEntries) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file has too many parts");
                }
                String name = entry.getName() == null ? "" : entry.getName().replace('\\', '/');
                if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file contains an unsafe path");
                }
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".zip") || lower.endsWith(".7z") || lower.endsWith(".rar") || lower.endsWith(".exe")) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "Nested archives are not allowed");
                }
                long declared = entry.getSize();
                byte[] payload = readBounded(zip);
                uncompressed += payload.length;
                if (declared > 0 && declared > maxUncompressedBytes) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file is too large when unpacked");
                }
                if (uncompressed > maxUncompressedBytes) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file is too large when unpacked");
                }
                if (declared > 0 && payload.length > 0 && declared / (double) Math.max(payload.length, 1) > 100) {
                    throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file looks compressed unsafely");
                }
                if (lower.endsWith("[content_types].xml") || lower.equals("[content_types].xml")) {
                    contentTypes = new String(payload, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                }
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (ZipException ex) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "Encrypted or unreadable Office archives are not allowed");
        } catch (IOException ex) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file could not be read");
        }
        if (contentTypes == null) {
            throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This file is a zip archive, not an Office document");
        }
        boolean spreadsheet = contentTypes.contains("spreadsheetml");
        boolean word = contentTypes.contains("wordprocessingml");
        if (spreadsheet && !word) {
            return Kind.XLSX;
        }
        if (word && !spreadsheet) {
            return Kind.DOCX;
        }
        throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file type is not supported");
    }

    private byte[] readBounded(ZipInputStream zip) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = zip.read(chunk)) >= 0) {
            buffer.write(chunk, 0, read);
            if (buffer.size() > maxUncompressedBytes) {
                throw ApiException.badRequest("UNSUPPORTED_FILE_TYPE", "This Office file is too large when unpacked");
            }
        }
        return buffer.toByteArray();
    }

    public static boolean isZip(byte[] bytes) {
        return bytes != null && bytes.length >= 4
                && bytes[0] == 'P'
                && bytes[1] == 'K'
                && (bytes[2] == 3 || bytes[2] == 5 || bytes[2] == 7)
                && (bytes[3] == 4 || bytes[3] == 6 || bytes[3] == 8);
    }

    public enum Kind {
        XLSX,
        DOCX
    }
}
