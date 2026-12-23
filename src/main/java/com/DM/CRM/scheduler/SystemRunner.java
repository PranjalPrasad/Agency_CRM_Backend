package com.DM.CRM.scheduler;

import com.DM.CRM.enums.Role;
import com.DM.CRM.security.AuthUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Lets a job call a service that checks "who is calling" (role and client access), so the job keeps every business rule
 * (golden rule, state machine, client scope) instead of copying it.
 * runAsSystem = a built-in Owner called "System Automation" (user id 0, not in the users table, cannot log in).
 * runAs = one real user, for example a Manager, so the numbers in a digest email are limited to that Manager's clients.
 * The identity lives only inside the call and the previous one is always put back.
 */
@Component
public class SystemRunner {

    public static final Long SYSTEM_USER_ID = 0L;
    public static final String SYSTEM_NAME = "System Automation";

    public <T> T runAsSystem(Supplier<T> work) {
        return runAs(new AuthUser(SYSTEM_USER_ID, SYSTEM_NAME, Role.AGENCY_ADMIN, null), work);
    }

    public <T> T runAs(AuthUser user, Supplier<T> work) {
        SecurityContext previous = SecurityContextHolder.getContext();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        SecurityContextHolder.setContext(context);
        try {
            return work.get();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }
}