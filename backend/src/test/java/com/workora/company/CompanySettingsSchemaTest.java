package com.workora.company;

import com.workora.common.exception.ApiException;
import com.workora.company.service.CompanySettingsSchema;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompanySettingsSchemaTest {

    @Test
    void acceptsEmptySettingsAndRejectsUnsupportedKeys() {
        assertTrue(CompanySettingsSchema.normalize(Map.of(), Map.of()).isEmpty());
        assertThrows(ApiException.class, () -> CompanySettingsSchema.normalize(Map.of("featureX", true), Map.of()));
    }

    @Test
    void preservesUnchangedLegacyKeys() {
        Map<String, Object> existing = Map.of("legacyFlag", true);
        Map<String, Object> normalized = CompanySettingsSchema.normalize(existing, existing);
        assertEquals(true, normalized.get("legacyFlag"));
    }
}
