package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.CampaignResponse;
import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.CampaignCreative;
import com.DM.CRM.entity.OAuthToken;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.IntegrationStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.CampaignMapper;
import com.DM.CRM.provider.MetaProvider;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.CampaignCreativeRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.OAuthTokenRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.security.TokenCryptoService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.CampaignPublishService;
import com.DM.CRM.service.CreativeService;
import com.DM.CRM.service.IntegrationLogService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.CampaignStateMachine;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 12: publish, pause, resume and complete.
 * Golden rule: publish and resume check AGAIN that every linked creative is Approved, right before the provider call.
 * A creative that became Outdated after a price change therefore blocks the campaign until it is approved again.
 * The provider is called BEFORE the status changes. If it fails, nothing is saved and the failure is written to the
 * integration log (that log line is kept even though this transaction rolls back).
 * META campaigns use MetaProvider (mock now, live later). Other platforms are launched by hand on that platform;
 * the CRM only records the status and the audit line says so.
 */
@Service
@Transactional
public class CampaignPublishServiceImpl implements CampaignPublishService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};

    private final CampaignRepository campaignRepository;
    private final CampaignCreativeRepository campaignCreativeRepository;
    private final AdAccountRepository adAccountRepository;
    private final OAuthTokenRepository tokenRepository;
    private final TokenCryptoService tokenCryptoService;
    private final MetaProvider metaProvider;
    private final CreativeService creativeService;
    private final IntegrationLogService logService;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final CampaignMapper campaignMapper;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public CampaignPublishServiceImpl(CampaignRepository campaignRepository,
                                      CampaignCreativeRepository campaignCreativeRepository,
                                      AdAccountRepository adAccountRepository,
                                      OAuthTokenRepository tokenRepository,
                                      TokenCryptoService tokenCryptoService,
                                      MetaProvider metaProvider,
                                      CreativeService creativeService,
                                      IntegrationLogService logService,
                                      CurrentUserService currentUserService,
                                      ClientAccessService clientAccessService,
                                      CampaignMapper campaignMapper,
                                      AuditService auditService,
                                      NotificationService notificationService) {
        this.campaignRepository = campaignRepository;
        this.campaignCreativeRepository = campaignCreativeRepository;
        this.adAccountRepository = adAccountRepository;
        this.tokenRepository = tokenRepository;
        this.tokenCryptoService = tokenCryptoService;
        this.metaProvider = metaProvider;
        this.creativeService = creativeService;
        this.logService = logService;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.campaignMapper = campaignMapper;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Override
    public CampaignResponse publish(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.APPROVED && campaign.getStatus() != CampaignStatus.SCHEDULED) {
            throw new ConflictException("Only an approved or scheduled campaign can be published. Current status: "
                    + campaign.getStatus().getLabel());
        }
        // golden rule: only Approved creatives may go live
        creativeService.assertApprovedForPublish(campaign.getClientId(), creativeIdsOf(campaign));
        assertNotEnded(campaign);

        boolean onMeta = campaign.getPlatform() == Platform.META;
        String externalId = campaign.getExternalCampaignId();
        if (onMeta) {
            AdAccount account = metaAccountOf(campaign);
            String token = accessTokenOf(account);
            if (externalId == null) {
                externalId = createOnMeta(campaign, account, token);
            }
            setActiveOnMeta(campaign, externalId, token, true, "Campaign publish");
            logService.record(campaign.getClientId(), Platform.META, "Campaign publish", IntegrationLogStatus.SUCCESS,
                    cut("Campaign " + campaign.getName() + " is live on Meta (" + externalId + ")", 480));
        }
        CampaignStateMachine.assertCanMove(campaign.getStatus(), CampaignStatus.ACTIVE);
        campaign.setStatus(CampaignStatus.ACTIVE);
        campaign.setExternalCampaignId(externalId);
        campaign.setPublishedAt(Instant.now());
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                onMeta ? "Published campaign " + saved.getName() + " on Meta"
                        : "Marked campaign " + saved.getName() + " live. It was launched on "
                        + saved.getPlatform().getLabel() + " outside the CRM");
        notificationService.notifyClient(saved.getClientId(), notice(NotificationType.GENERAL,
                "Your campaign is live", saved.getName() + " is now running", saved));
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignResponse pause(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.ACTIVE) {
            throw new ConflictException("Only an active campaign can be paused. Current status: "
                    + campaign.getStatus().getLabel());
        }
        switchOnPlatform(campaign, false, "Campaign pause");
        CampaignStateMachine.assertCanMove(campaign.getStatus(), CampaignStatus.PAUSED);
        campaign.setStatus(CampaignStatus.PAUSED);
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Paused campaign " + saved.getName());
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignResponse resume(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.PAUSED) {
            throw new ConflictException("Only a paused campaign can be resumed. Current status: "
                    + campaign.getStatus().getLabel());
        }
        // golden rule again: a creative may have become Outdated while the campaign was paused
        creativeService.assertApprovedForPublish(campaign.getClientId(), creativeIdsOf(campaign));
        assertNotEnded(campaign);

        switchOnPlatform(campaign, true, "Campaign resume");
        CampaignStateMachine.assertCanMove(campaign.getStatus(), CampaignStatus.ACTIVE);
        campaign.setStatus(CampaignStatus.ACTIVE);
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Resumed campaign " + saved.getName());
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignResponse complete(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.ACTIVE && campaign.getStatus() != CampaignStatus.PAUSED) {
            throw new ConflictException("Only an active or paused campaign can be completed. Current status: "
                    + campaign.getStatus().getLabel());
        }
        if (campaign.getStatus() == CampaignStatus.ACTIVE) {
            // a running Meta campaign must stop on Meta too, or it keeps spending money
            switchOnPlatform(campaign, false, "Campaign complete");
        }
        CampaignStateMachine.assertCanMove(campaign.getStatus(), CampaignStatus.COMPLETED);
        campaign.setStatus(CampaignStatus.COMPLETED);
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Completed campaign " + saved.getName());
        notificationService.notifyClient(saved.getClientId(), notice(NotificationType.GENERAL,
                "Campaign completed", saved.getName() + " has finished", saved));
        return campaignMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ provider calls

    /** Pause or resume on the platform. Does nothing for non-Meta campaigns or a campaign never created on Meta. */
    private void switchOnPlatform(Campaign campaign, boolean active, String event) {
        if (campaign.getPlatform() != Platform.META || campaign.getExternalCampaignId() == null) {
            return;
        }
        AdAccount account = metaAccountOf(campaign);
        String token = accessTokenOf(account);
        setActiveOnMeta(campaign, campaign.getExternalCampaignId(), token, active, event);
        logService.record(campaign.getClientId(), Platform.META, event, IntegrationLogStatus.SUCCESS,
                cut("Campaign " + campaign.getName() + (active ? " resumed" : " paused") + " on Meta", 480));
    }

    private String createOnMeta(Campaign campaign, AdAccount account, String token) {
        try {
            return metaProvider.createCampaign(token, account.getExternalId(), campaign.getName(), campaign.getObjective(),
                    campaign.getBudget(), campaign.getStartDate(), campaign.getEndDate());
        } catch (RuntimeException ex) {
            logFailure(campaign, "Campaign publish", ex);
            throw ex;
        }
    }

    private void setActiveOnMeta(Campaign campaign, String externalId, String token, boolean active, String event) {
        try {
            metaProvider.setCampaignActive(token, externalId, active);
        } catch (RuntimeException ex) {
            logFailure(campaign, event, ex);
            throw ex;
        }
    }

    private void logFailure(Campaign campaign, String event, RuntimeException ex) {
        logService.record(campaign.getClientId(), Platform.META, event, IntegrationLogStatus.ERROR,
                cut("Campaign " + campaign.getName() + ": " + ex.getMessage(), 480));
    }

    private AdAccount metaAccountOf(Campaign campaign) {
        if (campaign.getAdAccountId() == null) {
            throw new ValidationException("Choose a connected Meta ad account for this campaign first");
        }
        AdAccount account = adAccountRepository.findById(campaign.getAdAccountId())
                .orElseThrow(() -> new ValidationException("The ad account of this campaign was not found"));
        if (!account.getClientId().equals(campaign.getClientId()) || account.getPlatform() != Platform.META) {
            throw new ValidationException("The ad account is not a Meta account of this client");
        }
        if (account.getStatus() == IntegrationStatus.DISCONNECTED || account.getStatus() == IntegrationStatus.EXPIRED) {
            throw new ValidationException("The Meta ad account is " + account.getStatus().getLabel().toLowerCase()
                    + ". Reconnect it in Integrations");
        }
        return account;
    }

    /** Decrypts the token. It stays inside this method call and is never returned to the browser or logged. */
    private String accessTokenOf(AdAccount account) {
        if (account.getOauthTokenId() == null) {
            throw new ValidationException("The Meta login is missing. Reconnect the ad account in Integrations");
        }
        OAuthToken token = tokenRepository.findByIdAndClientId(account.getOauthTokenId(), account.getClientId())
                .orElseThrow(() -> new ValidationException("The Meta login is missing. Reconnect the ad account in Integrations"));
        boolean expired = token.getStatus() == IntegrationStatus.EXPIRED
                || token.getStatus() == IntegrationStatus.DISCONNECTED
                || (token.getExpiresAt() != null && token.getExpiresAt().isBefore(Instant.now()));
        if (expired) {
            throw new ValidationException("The Meta login has expired. Reconnect the ad account in Integrations");
        }
        return tokenCryptoService.decrypt(token.getAccessTokenEnc());
    }

    // ------------------------------------------------------------------ helpers

    private List<Long> creativeIdsOf(Campaign campaign) {
        List<Long> ids = new ArrayList<>();
        for (CampaignCreative link : campaignCreativeRepository.findByCampaignId(campaign.getId())) {
            ids.add(link.getCreativeId());
        }
        return ids;
    }

    private void assertNotEnded(Campaign campaign) {
        if (campaign.getEndDate().isBefore(DateTimeUtil.today())) {
            throw new ValidationException("The end date has passed. Complete the campaign or change the dates");
        }
    }

    private Campaign findCampaign(Long id) {
        Campaign campaign = campaignRepository.findById(id).orElseThrow(() -> new NotFoundException("Campaign not found"));
        clientAccessService.assertCanAccess(campaign.getClientId());
        return campaign;
    }

    private NotificationRequest notice(NotificationType type, String title, String message, Campaign campaign) {
        return new NotificationRequest(type, cut(title, 150), cut(message, 500), campaign.getId(),
                "campaigns.html?id=" + campaign.getId());
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }
}