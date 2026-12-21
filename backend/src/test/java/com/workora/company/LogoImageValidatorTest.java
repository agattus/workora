package com.workora.company;

import com.workora.common.exception.ApiException;
import com.workora.company.service.LogoImageValidator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LogoImageValidatorTest {

    @Test
    void detectsSupportedSignaturesAndRejectsOtherContent() {
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        byte[] webp = new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        assertEquals("png", LogoImageValidator.detect(png).extension());
        assertEquals("jpg", LogoImageValidator.detect(jpeg).extension());
        assertEquals("webp", LogoImageValidator.detect(webp).extension());
        assertThrows(ApiException.class, () -> LogoImageValidator.detect("hello".getBytes()));
    }
}
