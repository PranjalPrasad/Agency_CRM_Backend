package com.DM.CRM.security;

import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.exception.UnauthorizedException;
import com.DM.CRM.repository.UserClientAccessRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Who is calling: userId, role and assigned client ids. Used by every service.
 */
@Service
public class CurrentUserService {

    private final UserClientAccessRepository userClientAccessRepository;

    public CurrentUserService(UserClientAccessRepository userClientAccessRepository) {
        this.userClientAccessRepository = userClientAccessRepository;
    }

    public AuthUser getAuthUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthUser authUser)) {
            throw new UnauthorizedException("Authentication required");
        }
        return authUser;
    }

    public Long getUserId() {
        return getAuthUser().getUserId();
    }

    /** The caller's agency. Every query is already limited to it (TenantEntity); this is for code that needs the id. */
    public Long getAgencyId() {
        return getAuthUser().getAgencyId();
    }

    public Role getRole() {
        return getAuthUser().getRole();
    }

    /** The one client of a client user. Null for agency staff. */
    public Long getClientId() {
        return getAuthUser().getClientId();
    }

    public boolean isOwner() {
        return getRole() == Role.AGENCY_ADMIN;
    }

    /**
     * Client ids this user may open. Client users: their own client. Staff: rows in user_client_access.
     * The Owner may open every client, so for the Owner use ClientAccessService.hasAllClientAccess() first.
     */
    public Set<Long> getAssignedClientIds() {
        AuthUser user = getAuthUser();
        if (user.getRole().isClientRole()) {
            Set<Long> own = new HashSet<>();
            if (user.getClientId() != null) {
                own.add(user.getClientId());
            }
            return own;
        }
        return new HashSet<>(userClientAccessRepository.findClientIdsByUserId(user.getUserId()));
    }

    /** Throws 403 unless the caller has one of the roles. First line of role-restricted service methods. */
    public void assertAnyRole(Role... roles) {
        Role current = getRole();
        if (!Arrays.asList(roles).contains(current)) {
            throw new ForbiddenException("You do not have permission to do this");
        }
    }
}