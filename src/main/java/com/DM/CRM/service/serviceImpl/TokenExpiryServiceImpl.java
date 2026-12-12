package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.OAuthToken;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.IntegrationStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.OAuthTokenRepository;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.service.TokenExpiryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 19: expiring and expired ad-account logins. One transaction for the whole check (it is only quick database work).
 * Order matters: expired first, then "expiring soon", so a token that is already dead is not announced as "expiring".
 * Tokens are never decrypted or shown here.
 */
@Service
@Transactional
public class TokenExpiryServiceImpl implements TokenExpiryService {

    private static final int WARN_DAYS = 7;

    private final OAuthTokenRepository tokenRepository;
    private final AdAccountRepository adAccountRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public TokenExpiryServiceImpl(OAuthTokenRepository tokenRepository,
                                  AdAccountRepository adAccountRepository,
                                  NotificationService notificationService,
                                  AuditService auditService) {
        this.tokenRepository = tokenRepository;
        this.adAccountRepository = adAccountRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Override
    public String checkTokens() {
        Instant now = Instant.now();

        List<OAuthToken> expired = new ArrayList<>(tokenRepository.findByStatusAndExpiresAtBefore(IntegrationStatus.CONNECTED, now));
        expired.addAll(tokenRepository.findByStatusAndExpiresAtBefore(IntegrationStatus.EXPIRING, now));
        for (OAuthToken token : expired) {
            token.setStatus(IntegrationStatus.EXPIRED);
            tokenRepository.save(token);
            String names = markAccounts(token, IntegrationStatus.EXPIRED);
            auditService.record(AuditCategory.SECURITY, token.getClientId(), token.getId(),
                    token.getPlatform().getLabel() + " login expired" + names);
            notify(token, "Ad account login expired",
                    token.getPlatform().getLabel() + " login has expired" + names + ". Reconnect it in Integrations so numbers and leads keep coming.");
        }

        List<OAuthToken> expiring = tokenRepository.findByStatusAndExpiresAtBefore(IntegrationStatus.CONNECTED,
                now.plus(WARN_DAYS, ChronoUnit.DAYS));
        for (OAuthToken token : expiring) {
            token.setStatus(IntegrationStatus.EXPIRING);
            tokenRepository.save(token);
            String names = markAccounts(token, IntegrationStatus.EXPIRING);
            notify(token, "Ad account login expires soon",
                    token.getPlatform().getLabel() + " login expires within " + WARN_DAYS + " days" + names + ". Reconnect it in Integrations.");
        }
        return "Expired " + expired.size() + ", expiring soon " + expiring.size();
    }

    /** Sets the status on every ad account that uses the token. Returns " (Account A, Account B)" for the messages, or "". */
    private String markAccounts(OAuthToken token, IntegrationStatus status) {
        List<String> names = new ArrayList<>();
        for (AdAccount account : adAccountRepository.findByOauthTokenId(token.getId())) {
            if (account.getStatus() != IntegrationStatus.DISCONNECTED) {
                account.setStatus(status);
                adAccountRepository.save(account);
                names.add(account.getName());
            }
        }
        return names.isEmpty() ? "" : " (" + String.join(", ", names) + ")";
    }

    private void notify(OAuthToken token, String title, String message) {
        notificationService.notifyAgencyTeam(token.getClientId(), new NotificationRequest(NotificationType.AD_FAIL,
                cut(title, 150), cut(message, 500), token.getId(), "integrations.html"));
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }
}
