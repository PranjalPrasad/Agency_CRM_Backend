package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.security.SecureRandom;
import java.util.Base64;
import com.DM.CRM.dto.requestDto.SignupRequest;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.service.SignupService;
import com.DM.CRM.util.HashUtil;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Runs before anybody is signed in, so it uses JDBC and always writes agency_id itself. */
@Service
public class SignupServiceImpl implements SignupService {

    private static final Set<String> RESERVED = Set.of("www", "api", "admin", "platform", "mail");

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    private static final Logger log = LoggerFactory.getLogger(SignupServiceImpl.class);

    private final EmailProvider emailProvider;
    private final String publicUrl;
    private final int trialDays;

    public SignupServiceImpl(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, EmailProvider emailProvider,
                             @Value("${app.public-url:http://localhost:5510}") String publicUrl,
                             @Value("${app.trial-days:14}") int trialDays) {
        this.emailProvider = emailProvider;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
        this.trialDays = trialDays;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public boolean available(String subdomain) {
        String slug = subdomain.trim().toLowerCase();
        return slug.matches("[a-z0-9][a-z0-9-]{1,61}[a-z0-9]") && !RESERVED.contains(slug)
                && jdbc.queryForObject("select count(*) from agencies where slug = ?", Integer.class, slug) == 0;
    }

    @Override
    @Transactional
    public void signup(SignupRequest request) {
        SignupRequest.Workspace w = request.agency();
        SignupRequest.Admin a = request.admin();
        String email = a.email().trim().toLowerCase();
        if (!available(w.subdomain())) {
            throw new ConflictException("This address is taken. Try another.");
        }
        if (jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email) > 0) {
            throw new ConflictException("An account with this email already exists.");
        }
        jdbc.update("insert into agencies (name, slug, status, country, default_currency, timezone, created_at, "
                        + "updated_at) values (?, ?, 'TRIAL', ?, ?, ?, utc_timestamp(6), utc_timestamp(6))",
                w.name().trim(), w.subdomain(), w.country(), w.currency(), w.timeZone());
        Long agencyId = jdbc.queryForObject("select id from agencies where slug = ?", Long.class, w.subdomain());
        jdbc.update("insert into users (agency_id, email, password_hash, full_name, phone, role, status, created_at, "
                        + "updated_at) values (?, ?, ?, ?, ?, 'AGENCY_ADMIN', 'INVITED', utc_timestamp(6), utc_timestamp(6))",
                agencyId, email, passwordEncoder.encode(a.password()), a.name().trim(), a.phone());
        String[][] stages = {{"New", "OPEN"}, {"Contacted", "OPEN"}, {"Qualified", "OPEN"}, {"Won", "WON"}, {"Lost", "LOST"}};
        for (int i = 0; i < stages.length; i++) {
            jdbc.update("insert into pipeline_stages (agency_id, name, sort_order, kind, active, created_at, updated_at) "
                            + "values (?, ?, ?, ?, 1, utc_timestamp(6), utc_timestamp(6))",
                    agencyId, stages[i][0], i + 1, stages[i][1]);
        }
        seedDefaults(agencyId);
        jdbc.update("update agencies set trial_ends_at = timestampadd(day, ?, utc_timestamp(6)) where id = ?",
                trialDays, agencyId);
        sendVerification(email);
    }

    @Override
    public Map<String, String> inviteInfo(String token) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "select u.full_name, u.role, a.name as agency, u.invite_expires_at > utc_timestamp(6) as valid "
                        + "from users u join agencies a on a.id = u.agency_id where u.invite_token_hash = ?",
                HashUtil.sha256Hex(token.trim()));
        if (rows.isEmpty()) {
            throw new AppException("INVITE_NOT_FOUND", "We could not find this invite.", HttpStatus.NOT_FOUND);
        }
        Map<String, Object> row = rows.get(0);
        if (!(row.get("valid") instanceof Number n && n.intValue() == 1)) {
            throw new AppException("INVITE_EXPIRED", "This invite has expired.", HttpStatus.GONE);
        }
        return Map.of("agencyName", (String) row.get("agency"), "role", (String) row.get("role"),
                "name", (String) row.get("full_name"));
    }

    @Override
    @Transactional
    public String renameInvitee(String token, String name) {
        inviteInfo(token);
        String hash = HashUtil.sha256Hex(token.trim());
        jdbc.update("update users set full_name = ? where invite_token_hash = ?", name.trim(), hash);
        return jdbc.queryForObject("select email from users where invite_token_hash = ?", String.class, hash);
    }

    @Override
    @Transactional
    public void verifyEmail(String token) {
        int changed = jdbc.update("update users set status = 'ACTIVE', email_verify_hash = null, "
                        + "email_verify_expires_at = null, updated_at = utc_timestamp(6) "
                        + "where email_verify_hash = ? and email_verify_expires_at > utc_timestamp(6) "
                        + "and status = 'INVITED'",
                HashUtil.sha256Hex(token.trim()));
        if (changed == 0) {
            throw new AppException("BAD_LINK", "This link is invalid or has expired.", HttpStatus.BAD_REQUEST);
        }
    }

    /** Says nothing about whether the account exists. At most one email a minute. */
    @Override
    @Transactional
    public void resendVerification(String email) {
        String address = email.trim().toLowerCase();
        Integer due = jdbc.queryForObject("select count(*) from users where email = ? and status = 'INVITED' "
                + "and email_verify_hash is not null and email_verify_expires_at < "
                + "timestampadd(minute, 1439, utc_timestamp(6))", Integer.class, address);
        if (due != null && due > 0) {
            sendVerification(address);
        }
    }

    private void sendVerification(String email) {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        jdbc.update("update users set email_verify_hash = ?, "
                        + "email_verify_expires_at = timestampadd(hour, 24, utc_timestamp(6)) where email = ?",
                HashUtil.sha256Hex(token), email);
        String link = publicUrl + "/verify-email.html?token=" + token;
        String body = "<p><a href=\"" + link + "\">Verify your email</a></p><p>This link works for 24 hours.</p>";
        // send only after the account is really saved
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    emailProvider.send(new EmailMessage(email, "Verify your email", body));
                    if (emailProvider.getClass().getSimpleName().startsWith("Log")) {
                        log.info("[DEV ONLY] verify link for {}: {}", email, link);
                    }
                } catch (RuntimeException ex) {
                    log.warn("Could not send the verification email to {}: {}", email, ex.getMessage());
                }
            }
        });
    }

    private void seedDefaults(Long agencyId) {
        Object[][] rules = {{"CALL", 1}, {"WHATSAPP", 1}, {"EMAIL", 2}, {"MEETING", 7}};
        for (Object[] rule : rules) {
            jdbc.update("insert into activity_rules (agency_id, activity_type, follow_up_days, max_attempts, "
                            + "created_at, updated_at) values (?, ?, ?, 5, utc_timestamp(6), utc_timestamp(6))",
                    agencyId, rule[0], rule[1]);
        }
        for (String type : new String[]{"APPROVAL", "RESPONSE", "OUTDATED", "LEAD", "DUE", "OVERDUE", "AD_FAIL",
                "REPORT", "TASK", "PAYMENT", "GENERAL"}) {
            boolean byEmail = !type.equals("TASK") && !type.equals("GENERAL");
            jdbc.update("insert into notification_prefs (agency_id, type, in_app, email, whatsapp, created_at, "
                            + "updated_at) values (?, ?, 1, ?, 0, utc_timestamp(6), utc_timestamp(6))",
                    agencyId, type, byEmail);
        }
    }
}