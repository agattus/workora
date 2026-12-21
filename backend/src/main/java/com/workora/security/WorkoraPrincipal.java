package com.workora.security;

import com.workora.identity.domain.RoleCode;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class WorkoraPrincipal implements UserDetails {

    private final UUID userId;
    private final UUID membershipId;
    private final UUID tenantId;
    private final RoleCode role;
    private final Set<String> permissions;
    private final String email;
    private final String fullName;

    public WorkoraPrincipal(UUID userId, UUID membershipId, UUID tenantId, RoleCode role,
                            Set<String> permissions, String email, String fullName) {
        this.userId = userId;
        this.membershipId = membershipId;
        this.tenantId = tenantId;
        this.role = role;
        this.permissions = permissions;
        this.email = email;
        this.fullName = fullName;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getMembershipId() {
        return membershipId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public RoleCode getRole() {
        return role;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public String getFullName() {
        return fullName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Stream.concat(
                        Stream.of(new SimpleGrantedAuthority("ROLE_" + role.name())),
                        permissions.stream().map(SimpleGrantedAuthority::new)
                )
                .collect(Collectors.toSet());
    }

    @Override
    public String getPassword() {
        return "";
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
