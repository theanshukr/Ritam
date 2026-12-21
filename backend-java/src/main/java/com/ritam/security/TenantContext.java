package com.ritam.security;

import com.ritam.common.exception.ForbiddenException;
import com.ritam.user.entity.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Resolves the authenticated user and enforces organization-level multi-tenancy.
 * Never trusts organization IDs supplied directly by client payloads.
 */
@Component
public class TenantContext {

    public RitamUserDetails currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof RitamUserDetails details)) {
            throw new ForbiddenException("Authenticated user context required");
        }
        return details;
    }

    public UUID currentUserId() {
        return currentUser().getUserId();
    }

    public UUID currentOrganizationId() {
        return currentUser().getOrganizationId();
    }

    public boolean isElevatedAuthority() {
        Role role = currentUser().getRole();
        return role == Role.ADMIN || role == Role.AUTHORITY;
    }

    public void assertOrganizationAccess(UUID resourceOrgId) {
        if (isElevatedAuthority()) {
            return;
        }
        UUID userOrg = currentOrganizationId();
        if (userOrg == null || resourceOrgId == null || !userOrg.equals(resourceOrgId)) {
            throw new ForbiddenException("Access denied: resource belongs to another organization");
        }
    }
}
