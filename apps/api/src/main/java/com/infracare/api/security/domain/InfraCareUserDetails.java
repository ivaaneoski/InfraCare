package com.infracare.api.security.domain;

import com.infracare.api.security.persistence.AppUserEntity;
import com.infracare.contracts.Role;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class InfraCareUserDetails implements UserDetails {

    private final UUID id;
    private final String username;
    private final String passwordHash;
    private final String displayName;
    private final String email;
    private final Role role;
    private final boolean enabled;
    private final Instant lockedUntil;

    public InfraCareUserDetails(AppUserEntity entity) {
        this.id = entity.getId();
        this.username = entity.getUsername();
        this.passwordHash = entity.getPasswordHash();
        this.displayName = entity.getDisplayName();
        this.email = entity.getEmail();
        this.role = entity.getRole();
        this.enabled = entity.isEnabled();
        this.lockedUntil = entity.getLockedUntil();
    }

    public UUID getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonLocked() {
        return lockedUntil == null || Instant.now().isAfter(lockedUntil);
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }
}
