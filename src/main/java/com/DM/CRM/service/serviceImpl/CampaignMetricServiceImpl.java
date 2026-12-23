package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.CampaignMetricRequest;
import com.DM.CRM.dto.responseDto.CampaignMetricResponse;
import com.DM.CRM.dto.responseDto.CampaignMetricsResponse;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.CampaignMetric;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.CampaignMapper;
import com.DM.CRM.repository.CampaignMetricRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.CampaignMetricService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Step 12: daily numbers of a campaign.
 * Reading: every user who may open the campaign (client users never see drafts).
 * Writing: Owner, Manager and Ads manager, only after the campaign is live, never for a future day.
 * The daily sync job (Step 18) will write the same rows with source SYNC.
 */
@Service
@Transactional
public class CampaignMetricServiceImpl implements CampaignMetricService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final LocalDate FAR_PAST = LocalDate.of(2000, 1, 1);
    private static final LocalDate FAR_FUTURE = LocalDate.of(2100, 12, 31);
    private static final String SOURCE_MANUAL = "MANUAL";

    private final CampaignRepository campaignRepository;
    private final CampaignMetricRepository metricRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final CampaignMapper campaignMapper;
    private final AuditService auditService;

    public CampaignMetricServiceImpl(CampaignRepository campaignRepository,
                                     CampaignMetricRepository metricRepository,
                                     CurrentUserService currentUserService,
                                     ClientAccessService clientAccessService,
                                     CampaignMapper campaignMapper,
                                     AuditService auditService) {
        this.campaignRepository = campaignRepository;
        this.metricRepository = metricRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.campaignMapper = campaignMapper;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignMetricsResponse get(Long campaignId, LocalDate from, LocalDate to) {
        findCampaign(campaignId);

        if (from != null && to != null && from.isAfter(to)) {
            throw new ValidationException("'from' cannot be after 'to'");
        }
        List<CampaignMetric> rows = metricRepository.findRange(campaignId,
                from == null ? FAR_PAST : from, to == null ? FAR_FUTURE : to);
        return new CampaignMetricsResponse(campaignId, from, to, campaignMapper.summarize(rows),
                campaignMapper.toMetricResponses(rows));
    }

    @Override
    public CampaignMetricResponse save(Long campaignId, CampaignMetricRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(campaignId);
        CampaignStatus status = campaign.getStatus();
        if (status != CampaignStatus.ACTIVE && status != CampaignStatus.PAUSED && status != CampaignStatus.COMPLETED) {
            throw new ConflictException("Numbers can be added after the campaign is live. Current status: " + status.getLabel());
        }
        if (request.date().isAfter(DateTimeUtil.today())) {
            throw new ValidationException("The date cannot be in the future");
        }
        if (request.clicks() > request.impressions()) {
            throw new ValidationException("Clicks cannot be more than impressions");
        }
        if (request.reach() > request.impressions()) {
            throw new ValidationException("Reach cannot be more than impressions");
        }
        CampaignMetric row = metricRepository.findByCampaignIdAndMetricDate(campaignId, request.date())
                .orElseGet(CampaignMetric::new);
        row.setClientId(campaign.getClientId());
        row.setCampaignId(campaignId);
        row.setMetricDate(request.date());
        row.setSpend(MoneyUtil.round(request.spend()));
        row.setImpressions(request.impressions());
        row.setReach(request.reach());
        row.setClicks(request.clicks());
        row.setLeads(request.leads());
        row.setConversions(request.conversions());
        row.setSource(SOURCE_MANUAL);
        CampaignMetric saved = metricRepository.save(row);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, campaign.getClientId(), campaign.getId(),
                "Entered numbers of " + saved.getMetricDate() + " for campaign " + campaign.getName()
                        + ": spend " + saved.getSpend() + ", leads " + saved.getLeads());
        return campaignMapper.toMetricResponse(saved);
    }

    private Campaign findCampaign(Long id) {
        Campaign campaign = campaignRepository.findById(id).orElseThrow(() -> new NotFoundException("Campaign not found"));
        clientAccessService.assertCanAccess(campaign.getClientId());
        if (currentUserService.getRole().isClientRole() && campaign.getStatus() == CampaignStatus.DRAFT) {
            throw new NotFoundException("Campaign not found");
        }
        return campaign;
    }
}