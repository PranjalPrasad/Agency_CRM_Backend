package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.User;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import com.DM.CRM.service.AccountEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * The link opens index.html, which shows the "Set a new password" form when it sees ?mode=...&token=...
 * With app.provider.email=log nothing is sent, so the link is printed in the server log for local testing.
 */
@Service
public class AccountEmailServiceImpl implements AccountEmailService {

    private static final Logger log = LoggerFactory.getLogger(AccountEmailServiceImpl.class);

    private final EmailProvider emailProvider;
    private final String publicUrl;
    private final com.DM.CRM.service.AgencyProfile agency;

    public AccountEmailServiceImpl(EmailProvider emailProvider,
                                   @Value("${app.public-url:http://localhost:5510}") String publicUrl,
                                   com.DM.CRM.service.AgencyProfile agency) {
        this.emailProvider = emailProvider;
        this.agency = agency;
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    @Override
    public boolean sendInvite(User user, String rawToken) {
        String link = link("invite", rawToken);
        String body = "<p>Hi " + escape(user.getFullName()) + ",</p>"
                + "<p>You have been invited to " + escape(agency.name()) + " as <b>" + escape(user.getRole().getLabel()) + "</b>.</p>"
                + "<p><a href=\"" + link + "\">Set your password and sign in</a></p>"
                + "<p>This link works for 72 hours. If you did not expect this email, ignore it.</p>";
        return send(user, "You are invited to " + agency.name(), body, link);
    }

    @Override
    public boolean sendPasswordReset(User user, String rawToken) {
        String link = link("reset", rawToken);
        String body = "<p>Hi " + escape(user.getFullName()) + ",</p>"
                + "<p>We got a request to reset your " + escape(agency.name()) + " password.</p>"
                + "<p><a href=\"" + link + "\">Choose a new password</a></p>"
                + "<p>This link works for 60 minutes. If you did not ask for it, ignore this email: your password stays the same.</p>";
        return send(user, "Reset your " + agency.name() + " password", body, link);
    }

    private boolean send(User user, String subject, String htmlBody, String link) {
        try {
            emailProvider.send(new EmailMessage(user.getEmail(), subject, htmlBody));
            // The link is a secret. It is printed only while the email provider is the log-only mock.
            if (emailProvider.getClass().getSimpleName().startsWith("Log")) {
                log.info("[DEV ONLY] {} link for {}: {}", subject, user.getEmail(), link);
            }
            return true;
        } catch (RuntimeException ex) {
            log.warn("Could not send '{}' to {}: {}", subject, user.getEmail(), ex.getMessage());
            return false;
        }
    }

    private String link(String mode, String rawToken) {
        return publicUrl + "/index.html?mode=" + mode + "&token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
