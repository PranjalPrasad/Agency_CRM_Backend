package com.DM.CRM.security;


import com.DM.CRM.enums.Role;
import com.DM.CRM.tenant.TenantContext;

/**
 * The signed-in user as seen by Spring Security (the Authentication principal).
 * Built by JwtAuthFilter from the database, so role changes and disabled users take effect at once.
 */
public class AuthUser {

    private final Long userId;
    private final String email;
    private final Role role;
    private final Long clientId;
    private final Long agencyId;

    public AuthUser(Long userId, String email, Role role, Long clientId, Long agencyId) {
        this.userId = userId;
        this.email = email;
        this.role = role;
        this.clientId = clientId;
        this.agencyId = agencyId;
    }

    /** Takes the agency from the current thread (jobs and tests). */
    public AuthUser(Long userId, String email, Role role, Long clientId) {
        this(userId, email, role, clientId, TenantContext.agencyIdOrNull());
    }

    public Long getUserId() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    /** Only set for CLIENT_ADMIN and CLIENT_VIEWER. */
    public Long getClientId() {
        return clientId;
    }

    /** The agency this user belongs to. */
    public Long getAgencyId() {
        return agencyId;
    }
}
