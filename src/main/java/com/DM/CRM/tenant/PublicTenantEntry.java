package com.DM.CRM.tenant;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.enums.AgencyStatus;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.security.JwtService;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.util.HashUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * For the public auth endpoints (nobody is signed in): works out the agency and sets it on the thread.
 * The controller calls one of these BEFORE the service, because the service's transaction opens its Hibernate
 * session at the start of the method, and that is the moment the agency is read.
 * Unknown email or token: nothing is set, and the service then fails the normal way (bad credentials, bad link).
 */
@Component
public class PublicTenantEntry {

    private final AgencyResolver resolver;
    private final AgencyService agencyService;
    private final AgencyRepository agencyRepository;
    private final JwtService jwtService;

    public PublicTenantEntry(AgencyResolver resolver, AgencyService agencyService,
                             AgencyRepository agencyRepository, JwtService jwtService) {
        this.resolver = resolver;
        this.agencyService = agencyService;
        this.agencyRepository = agencyRepository;
        this.jwtService = jwtService;
    }

    /** Login. A cancelled workspace cannot sign in. A suspended one can (read-only). */
    public void forLogin(String email) {
        Long agencyId = email == null ? null : resolver.agencyIdByEmail(email.trim());
        enter(agencyId, true);
    }

    /** Forgot password: same, but never tells the caller anything about the account. */
    public void forForgotPassword(String email) {
        Long agencyId = email == null ? null : resolver.agencyIdByEmail(email.trim());
        enter(agencyId, false);
    }

    public void forMfaToken(String mfaToken) {
        Long agencyId = jwtService.parseMfaToken(mfaToken).agencyId();
        enter(agencyId, true);
    }

    public void forRefreshToken(String rawRefreshToken) {
        Long agencyId = rawRefreshToken == null ? null
                : resolver.agencyIdByRefreshTokenHash(HashUtil.sha256Hex(rawRefreshToken));
        enter(agencyId, true);
    }

    public void forResetOrInviteToken(String rawToken) {
        Long agencyId = rawToken == null ? null
                : resolver.agencyIdByResetOrInviteHash(HashUtil.sha256Hex(rawToken.trim()));
        enter(agencyId, false);
    }

    private void enter(Long agencyId, boolean failWhenCancelled) {
        if (agencyId == null) {
            return;
        }
        Agency agency = agencyRepository.findById(agencyId).orElse(null);
        if (agency == null) {
            return;
        }
        if (agency.getStatus() == AgencyStatus.CANCELLED) {
            if (failWhenCancelled) {
                throw new AppException("WORKSPACE_CANCELLED",
                        "This workspace is closed. Please contact the platform owner.", HttpStatus.FORBIDDEN);
            }
            return;
        }
        agencyService.enter(agencyId);
    }
}
