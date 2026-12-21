package com.workora.company.service;

import com.workora.common.exception.ApiException;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class CompanySettingsSchema {

    // Phase 0 has no configurable settings keys. Unknown keys are rejected unless they
    // already exist on the stored company record and are submitted unchanged.
    private static final Set<String> SUPPORTED_KEYS = Set.of();

    private CompanySettingsSchema() {
    }

    public static Map<String, Object> normalize(Map<String, Object> incoming, Map<String, Object> existing) {
        Map<String, Object> current = existing == null ? Map.of() : existing;
        if (incoming == null) {
            return new HashMap<>(current);
        }
        Map<String, Object> next = new HashMap<>();
        for (Map.Entry<String, Object> entry : incoming.entrySet()) {
            String key = entry.getKey();
            if (SUPPORTED_KEYS.contains(key)) {
                next.put(key, entry.getValue());
                continue;
            }
            if (current.containsKey(key) && Objects.equals(current.get(key), entry.getValue())) {
                next.put(key, entry.getValue());
                continue;
            }
            throw ApiException.badRequest("UNSUPPORTED_SETTING", "Unsupported company setting: " + key);
        }
        return next;
    }
}
