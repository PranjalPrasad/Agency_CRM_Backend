package com.DM.CRM.tenant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Finds the agency of a row BEFORE any agency is known (login, reset link, OAuth callback, webhooks).
 * Plain JDBC on purpose: Hibernate's tenant filter would hide these rows while no agency is set.
 * Every method returns null when nothing matches. Only ids come out; no other data leaves this class.
 */
@Component
public class AgencyResolver {

    private final JdbcTemplate jdbc;

    public AgencyResolver(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long agencyIdByEmail(String email) {
        return first("select agency_id from users where lower(email) = lower(?) limit 1", email);
    }

    /** Reset or invite link: only the SHA-256 hash of the token is stored. */
    public Long agencyIdByResetOrInviteHash(String tokenHash) {
        return first("select agency_id from users where reset_token_hash = ? or invite_token_hash = ? limit 1",
                tokenHash, tokenHash);
    }

    public Long agencyIdByRefreshTokenHash(String tokenHash) {
        return first("select u.agency_id from refresh_tokens r join users u on u.id = r.user_id "
                + "where r.token_hash = ? limit 1", tokenHash);
    }

    public Long agencyIdByOAuthState(String state) {
        if (state == null || state.isBlank()) {
            return null;
        }
        return first("select agency_id from oauth_states where state = ? limit 1", state);
    }

    public Long agencyIdByMetaFormId(String formId) {
        return first("select agency_id from meta_form_links where form_id = ? and active = 1 order by id desc limit 1",
                formId);
    }

    public Long agencyIdByPaymentLinkExternalId(String externalId) {
        return first("select agency_id from payment_links where external_id = ? limit 1", externalId);
    }

    /** Emails are unique across all agencies (one email = one agency in version 1). */
    public boolean emailExists(String email) {
        return agencyIdByEmail(email) != null;
    }

    private Long first(String sql, Object... args) {
        for (Object arg : args) {
            if (arg == null) {
                return null;
            }
        }
        List<Long> found = jdbc.queryForList(sql, Long.class, args);
        return found.isEmpty() ? null : found.get(0);
    }
}
