package com.DM.CRM.security;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ForbiddenException;
import com.DM.CRM.exception.ValidationException;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * Client data separation, the most important rule.
 * Call assertCanAccess(clientId) as the FIRST line of every service method that touches client data.
 * Owner passes. Client users must match their own client. Staff need an assignment.
 */
@Service
public class ClientAccessService {

    private final CurrentUserService currentUserService;

    public ClientAccessService(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    public void assertCanAccess(Long clientId) {
        if (!canAccess(clientId)) {
            throw new ForbiddenException("You do not have access to this client");
        }
    }

    public boolean canAccess(Long clientId) {
        if (clientId == null) {
            throw new ValidationException("clientId is required");
        }
        if (currentUserService.getRole() == Role.AGENCY_ADMIN) {
            return true;
        }
        return currentUserService.getAssignedClientIds().contains(clientId);
    }

    /** True for the Owner. Lists for the Owner need no client filter. */
    public boolean hasAllClientAccess() {
        return currentUserService.getRole() == Role.AGENCY_ADMIN;
    }

    /** Client ids to filter list queries with (for non-owners). */
    public Set<Long> accessibleClientIds() {
        return currentUserService.getAssignedClientIds();
    }
}