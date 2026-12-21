package com.workora.tenant;

import com.workora.common.exception.ApiException;
import com.workora.identity.domain.RoleCode;

import java.util.Set;
import java.util.UUID;

public final class TenantContext {

    private static final ThreadLocal<Snapshot> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Snapshot snapshot) {
        HOLDER.set(snapshot);
    }

    public static Snapshot current() {
        return HOLDER.get();
    }

    public static Snapshot require() {
        Snapshot snapshot = HOLDER.get();
        if (snapshot == null) {
            throw ApiException.unauthorized("Authentication is required");
        }
        return snapshot;
    }

    public static UUID requireTenantId() {
        return require().tenantId();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public record Snapshot(
            UUID userId,
            UUID membershipId,
            UUID tenantId,
            RoleCode role,
            Set<String> permissions,
            String email,
            String fullName
    ) {
        public boolean hasPermission(String permission) {
            return permissions.contains(permission);
        }
    }
}
