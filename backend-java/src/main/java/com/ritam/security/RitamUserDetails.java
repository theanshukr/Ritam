package com.ritam.security;

import com.ritam.user.entity.Role;
import com.ritam.user.entity.User;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Getter
public class RitamUserDetails implements UserDetails {

    private final UUID userId;
    private final String email;
    private final String password;
    private final String fullName;
    private final Role role;
    private final UUID organizationId;
    private final boolean active;
    private final Collection<? extends GrantedAuthority> authorities;

    public RitamUserDetails(User user) {
        this.userId = user.getId();
        this.email = user.getEmail();
        this.password = user.getHashedPassword();
        this.fullName = user.getFullName();
        this.role = user.getRole();
        this.organizationId = user.getOrganizationId();
        this.active = user.isActive();
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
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
        return active;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
