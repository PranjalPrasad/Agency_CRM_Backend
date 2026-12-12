package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.CampaignMetric;
import com.DM.CRM.entity.OAuthToken;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.IntegrationStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.provider.MetaProvider;
import com.DM.CRM.provider.dto.MetaInsightRow;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.CampaignMetricRepository;
import com.DM.CRM.repository.JobQueryRepository;
import com.DM.CRM.repository.OAuthTokenRepository;
import com.DM.CRM.security.TokenCryptoService;
import com.DM.CRM.service.IntegrationLogService;
import com.DM.CRM.service.MetricsSyncService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MoneyUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ArrayList;

/**
 * Step 19: daily metrics sync for Meta campaigns.
 * NOT one big transaction on purpose: the calls to Meta are slow and must not hold a database connection.
 * Every row is saved on its own, so one bad campaign never loses the others.
 * Rules kept: the same checks as typing numbers by hand (no future dates, clicks and reach not above impressions).
 * Conversions are NOT sent by Meta, so an existing value is kept and never overwritten with 0.
 * The access token is decrypted here only, used for the call, and never logged. An expired login is skipped and
 * written to the integration log once per run, so the Integrations screen shows why.
 */
@Service
public class MetricsSyncServiceImpl implements MetricsSyncService {

    private static final Logger LOG = LoggerFactory.getLogger(MetricsSyncServiceImpl.class);
    private static final String SOURCE_SYNC = "SYNC";

    private final JobQueryRepository jobQueryRepository;
    private final AdAccountRepository adAccountRepository;
    private final OAuthTokenRepository tokenRepository;
    private final CampaignMetricRepository metricRepository;
    private final TokenCryptoService tokenCryptoService;
    private final MetaProvider metaProvider;
    private final IntegrationLogService logService;

    public MetricsSyncServiceImpl(JobQueryRepository jobQueryRepository,
                                  AdAccountRepository adAccountRepository,
                                  OAuthTokenRepository tokenRepository,
                                  CampaignMetricRepository metricRepository,
                                  TokenCryptoService tokenCryptoService,
                                  MetaProvider metaProvider,
                                  IntegrationLogService logService) {
        this.jobQueryRepository = jobQueryRepository;
        this.adAccountRepository = adAccountRepository;
        this.tokenRepository = tokenRepository;
        this.metricRepository = metricRepository;
        this.tokenCryptoService = tokenCryptoService;
        this.metaProvider = metaProvider;
        this.logService = logService;
    }

    @Override
    public String syncMetrics(LocalDate from, LocalDate to) {
        List<Campaign> campaigns = jobQueryRepository.findMetaCampaignsToSync(DateTimeUtil.today().minusDays(3));
        Map<Long, List<Campaign>> byAccount = new LinkedHashMap<>();
        for (Campaign campaign : campaigns) {
            byAccount.computeIfAbsent(campaign.getAdAccountId(), key -> new ArrayList<>()).add(campaign);
        }

        int accounts = 0;
        int campaignsDone = 0;
        int saved = 0;
        int skipped = 0;
        int failed = 0;
        for (Map.Entry<Long, List<Campaign>> entry : byAccount.entrySet()) {
            AdAccount account = adAccountRepository.findById(entry.getKey()).orElse(null);
            if (account == null || account.getPlatform() != Platform.META) {
                continue;
            }
            String token = usableToken(account);
            if (token == null) {
                failed += entry.getValue().size();
                continue;
            }
            accounts++;
            for (Campaign campaign : entry.getValue()) {
                if (!campaign.getClientId().equals(account.getClientId())) {
                    continue;
                }
                try {
                    int[] counts = syncCampaign(token, campaign, from, to);
                    saved += counts[0];
                    skipped += counts[1];
                    campaignsDone++;
                } catch (RuntimeException ex) {
                    failed++;
                    LOG.warn("Metrics sync failed for campaign {}: {}", campaign.getId(), ex.getMessage());
                    logService.record(campaign.getClientId(), Platform.META, "Metrics sync", IntegrationLogStatus.ERROR,
                            cut("Campaign " + campaign.getName() + ": " + ex.getMessage()));
                }
            }
            account.setLastSyncAt(Instant.now());
            adAccountRepository.save(account);
            logService.record(account.getClientId(), Platform.META, "Metrics sync", IntegrationLogStatus.SUCCESS,
                    cut("Synced " + from + " to " + to + " for " + entry.getValue().size() + " campaign(s) of " + account.getName()));
        }
        return "Accounts " + accounts + ", campaigns " + campaignsDone + ", days saved " + saved
                + ", days skipped " + skipped + ", failed " + failed;
    }

    /** Returns {saved, skipped}. */
    private int[] syncCampaign(String token, Campaign campaign, LocalDate from, LocalDate to) {
        int saved = 0;
        int skipped = 0;
        LocalDate today = DateTimeUtil.today();
        List<MetaInsightRow> rows = metaProvider.fetchInsights(token, campaign.getExternalCampaignId(), from, to);
        for (MetaInsightRow row : rows) {
            boolean valid = row.date() != null && !row.date().isAfter(today)
                    && row.spend() != null && row.spend().signum() >= 0
                    && row.clicks() <= row.impressions() && row.reach() <= row.impressions();
            if (!valid) {
                skipped++;
                continue;
            }
            Optional<CampaignMetric> existing = metricRepository.findByCampaignIdAndMetricDate(campaign.getId(), row.date());
            CampaignMetric metric = existing.orElseGet(CampaignMetric::new);
            metric.setClientId(campaign.getClientId());
            metric.setCampaignId(campaign.getId());
            metric.setMetricDate(row.date());
            metric.setSpend(MoneyUtil.round(row.spend()));
            metric.setImpressions(row.impressions());
            metric.setReach(row.reach());
            metric.setClicks(row.clicks());
            metric.setLeads(row.leads());
            metric.setSource(SOURCE_SYNC);
            metricRepository.save(metric);
            saved++;
        }
        return new int[]{saved, skipped};
    }

    /** The decrypted token, or null (with a line in the integration log) when the login cannot be used. */
    private String usableToken(AdAccount account) {
        String problem = null;
        OAuthToken token = null;
        if (account.getStatus() == IntegrationStatus.DISCONNECTED || account.getStatus() == IntegrationStatus.EXPIRED
                || account.getStatus() == IntegrationStatus.PENDING) {
            problem = "ad account is " + account.getStatus().getLabel().toLowerCase();
        } else if (account.getOauthTokenId() == null) {
            problem = "no login is saved for this ad account";
        } else {
            token = tokenRepository.findByIdAndClientId(account.getOauthTokenId(), account.getClientId()).orElse(null);
            if (token == null) {
                problem = "the saved login was not found";
            } else if (token.getStatus() == IntegrationStatus.EXPIRED || token.getStatus() == IntegrationStatus.DISCONNECTED
                    || (token.getExpiresAt() != null && token.getExpiresAt().isBefore(Instant.now()))) {
                problem = "the login has expired";
            }
        }
        if (problem != null) {
            logService.record(account.getClientId(), Platform.META, "Metrics sync", IntegrationLogStatus.WARNING,
                    cut("Skipped " + account.getName() + ": " + problem + ". Reconnect it in Integrations"));
            return null;
        }
        return tokenCryptoService.decrypt(token.getAccessTokenEnc());
    }

    private static String cut(String value) {
        return value.length() <= 480 ? value : value.substring(0, 477) + "...";
    }
}
