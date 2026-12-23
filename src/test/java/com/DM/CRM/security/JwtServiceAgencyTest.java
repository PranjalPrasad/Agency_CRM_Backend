package com.DM.CRM.security;

import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.enums.Role;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The agency travels inside the access token and the short MFA token. */
class JwtServiceAgencyTest {

    private JwtService service() {
        return new JwtService(new SecurityProperties("test-secret-test-secret-test-secret-1234", "k", "test-issuer",
                "totp", 15, 5, 7, 30, 5, 15));
    }

    @Test
    void accessTokenCarriesTheAgency() {
        JwtService jwt = service();
        JwtPayload payload = jwt.parseAccessToken(jwt.generateAccessToken(9L, Role.AGENCY_ADMIN, null, 42L));

        assertThat(payload.userId()).isEqualTo(9L);
        assertThat(payload.agencyId()).isEqualTo(42L);
        assertThat(payload.role()).isEqualTo(Role.AGENCY_ADMIN);
    }

    @Test
    void mfaTokenCarriesTheAgencyToo() {
        JwtService jwt = service();
        assertThat(jwt.parseMfaToken(jwt.generateMfaToken(9L, 42L)).agencyId()).isEqualTo(42L);
    }
}