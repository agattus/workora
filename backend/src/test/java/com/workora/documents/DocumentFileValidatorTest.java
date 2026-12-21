package com.workora.documents;

import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.documents.validation.DocumentFileValidator;
import com.workora.documents.validation.OfficeArchiveInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentFileValidatorTest {

    private DocumentFileValidator validator;

    @BeforeEach
    void setUp() {
        validator = new DocumentFileValidator(new WorkoraProperties());
    }

    @Test
    void acceptsPdfPngAndJpegMagicBytes() {
        byte[] pdf = "%PDF-1.4 sample".getBytes(StandardCharsets.US_ASCII);
        assertEquals("application/pdf", validator.validate("spec.pdf", "application/pdf", pdf).contentType());
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        assertEquals("image/png", validator.validate("photo.png", "image/png", png).contentType());
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01};
        assertEquals("image/jpeg", validator.validate("site.jpg", "image/jpeg", jpeg).contentType());
    }

    @Test
    void rejectsExtensionMismatchAndUnsupportedTypes() {
        byte[] pdf = "%PDF-1.4".getBytes(StandardCharsets.US_ASCII);
        assertThrows(ApiException.class, () -> validator.validate("photo.png", "image/png", pdf));
        assertThrows(ApiException.class, () -> validator.validate("payload.exe", "application/octet-stream", pdf));
        assertThrows(ApiException.class, () -> validator.validate("../secret.pdf", "application/pdf", new byte[0]));
    }

    @Test
    void rejectsOversizedFiles() {
        WorkoraProperties properties = new WorkoraProperties();
        properties.getDocuments().setMaxBytes(8);
        DocumentFileValidator small = new DocumentFileValidator(properties);
        assertThrows(ApiException.class, () -> small.validate("spec.pdf", "application/pdf", "%PDF-1.4xxxx".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    void acceptsSpreadsheetArchiveAndRejectsPlainZip() throws Exception {
        byte[] xlsx = officeZip("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml");
        assertEquals(DocumentFileValidator.XLSX, validator.validate("boq.xlsx", DocumentFileValidator.XLSX, xlsx).contentType());
        byte[] zip = plainZip();
        ApiException error = assertThrows(ApiException.class, () -> validator.validate("files.zip", "application/zip", zip));
        assertEquals("UNSUPPORTED_FILE_TYPE", error.getCode());
        assertThrows(ApiException.class, () -> validator.validate("notes.xlsx", DocumentFileValidator.XLSX, zip));
    }

    @Test
    void rejectsOfficeArchivesWithTooManyParts() throws Exception {
        WorkoraProperties properties = new WorkoraProperties();
        properties.getDocuments().setMaxZipEntries(2);
        OfficeArchiveInspector inspector = new OfficeArchiveInspector(2, 1024);
        byte[] crowded = crowdedZip(3);
        ApiException error = assertThrows(ApiException.class, () -> inspector.inspect(crowded));
        assertTrue(error.getMessage().toLowerCase().contains("too many"));
        DocumentFileValidator tight = new DocumentFileValidator(properties);
        assertThrows(ApiException.class, () -> tight.validate("boq.xlsx", DocumentFileValidator.XLSX, crowded));
    }

    private byte[] officeZip(String contentType) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write(("<?xml version=\"1.0\"?><Types><Override ContentType=\"" + contentType + "\"/></Types>")
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private byte[] plainZip() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("readme.txt"));
            zip.write("hello".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private byte[] crowdedZip(int entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types><Override ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/></Types>"
                    .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            for (int i = 0; i < entries; i++) {
                zip.putNextEntry(new ZipEntry("part" + i + ".xml"));
                zip.write("x".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }
}
