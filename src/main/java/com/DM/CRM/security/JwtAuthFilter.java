package com.DM.CRM.security;
import com.DM.CRM.entity.Agency;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AgencyStatus;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.exception.UnauthorizedException;
import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.service.serviceImpl.AgencyServiceImpl;
import com.DM.CRM.tenant.AgencyResolver;
import com.DM.CRM.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Reads the Bearer token, finds the agency in it, and sets both the signed-in user and the agency (TenantContext).
 * Not a @Component on purpose: SecurityConfig creates it, so it runs once inside the security chain.
 * A bad or missing token just means "not signed in"; protected URLs then answer 401.
 * Always clears the agency at the end, so the next request on the same thread starts clean.
 * A SUSPENDED agency is read-only: anything but GET/HEAD/OPTIONS (and /api/auth/**) answers 403 WORKSPACE_SUSPENDED.
 * A CANCELLED agency is treated as not signed in.
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String BEARER = "Bearer ";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final AgencyRepository agencyRepository;
    private final AgencyService agencyService;
    private final AgencyResolver agencyResolver;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepository, AgencyRepository agencyRepository,
                         AgencyService agencyService, AgencyResolver agencyResolver) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.agencyRepository = agencyRepository;
        this.agencyService = agencyService;
        this.agencyResolver = agencyResolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith(BEARER)) {
                if (!authenticate(header.substring(BEARER.length()).trim(), request, response)) {
                    return;
                }
            } else {
                enterForOAuthCallback(request);
            }
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    /** Returns false when the request was already answered (suspended workspace). */
    private boolean authenticate(String token, HttpServletRequest request, HttpServletResponse response) throws IOException {
        try {
            JwtPayload payload = jwtService.parseAccessToken(token);
            Long agencyId = payload.agencyId();
            Agency agency = agencyId == null ? null : agencyRepository.findById(agencyId).orElse(null);
            if (agency == null || agency.getStatus() == AgencyStatus.CANCELLED) {
                return true;
            }
            TenantContext.set(agency.getId(), AgencyServiceImpl.zoneOf(agency));

            // the user is read inside the agency: a token cannot open a user of another agency
            Optional<User> found = userRepository.findById(payload.userId());
            if (found.isPresent() && found.get().getStatus() == EntityStatus.ACTIVE) {
                User user = found.get();
                AuthUser authUser = new AuthUser(user.getId(), user.getEmail(), user.getRole(), user.getClientId(), agency.getId());
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        authUser, null, List.of(new SimpleGrantedAuthority(user.getRole().getAuthority())));
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(authentication);
                SecurityContextHolder.setContext(context);

                if (agency.getStatus() == AgencyStatus.SUSPENDED && isWrite(request) && !isAuthPath(request)) {
                    JsonErrorWriter.write(response, HttpServletResponse.SC_FORBIDDEN, "WORKSPACE_SUSPENDED",
                            "This workspace is suspended and read-only. Please clear the pending payment.");
                    return false;
                }
            }
        } catch (UnauthorizedException e) {
            SecurityContextHolder.clearContext();
        }
        return true;
    }

    /** The public OAuth callbacks carry no token. The one-time state says which agency started the login. */
    private void enterForOAuthCallback(HttpServletRequest request) {
        if (request.getRequestURI().endsWith("/oauth/callback")) {
            Long agencyId = agencyResolver.agencyIdByOAuthState(request.getParameter("state"));
            if (agencyId != null) {
                agencyService.enter(agencyId);
            }
        }
    }

    private static boolean isWrite(HttpServletRequest request) {
        String method = request.getMethod();
        return !("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method));
    }

    private static boolean isAuthPath(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/api/auth/");
    }
}
