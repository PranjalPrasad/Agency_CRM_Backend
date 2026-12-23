package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.MetricsSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportRowResponse;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ReportMapper;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ReportQueryRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.ReportService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Step 16: performance report.
 * Who: Owner, Manager and Ads manager (their assigned clients) and the two client roles (their own client only).
 * The client scope is added to every query, so one client can never see the numbers of another.
 * Changing who may read reports is one line: the CAN_VIEW list below (and the same roles in ReportController).
 */
@Service
@Transactional(readOnly = true)
public class ReportServiceImpl implements ReportService {

    private static final Role[] CAN_VIEW = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN, Role.CLIENT_VIEWER};
    private static final int DEFAULT_DAYS = 30;
    private static final int MAX_DAYS = 366;
    private static final int MAX_CAMPAIGN_ROWS = 50;

    private final CurrentUserService currentUserService;
    private final ClientScopeResolver clientScopeResolver;
    private final ClientAccessService clientAccessService;
    private final CampaignRepository campaignRepository;
    private final ReportQueryRepository reportQueryRepository;
    private final ReportMapper reportMapper;

    public ReportServiceImpl(CurrentUserService currentUserService,
                             ClientScopeResolver clientScopeResolver,
                             ClientAccessService clientAccessService,
                             CampaignRepository campaignRepository,
                             ReportQueryRepository reportQueryRepository,
                             ReportMapper reportMapper) {
        this.currentUserService = currentUserService;
        this.clientScopeResolver = clientScopeResolver;
        this.clientAccessService = clientAccessService;
        this.campaignRepository = campaignRepository;
        this.reportQueryRepository = reportQueryRepository;
        this.reportMapper = reportMapper;
    }

    @Override
    public ReportPerformanceResponse performance(Long clientId, Long campaignId, LocalDate from, LocalDate to) {
        currentUserService.assertAnyRole(CAN_VIEW);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        Campaign campaign = campaignId == null ? null : findCampaign(campaignId, clientId);

        LocalDate end = to == null ? DateTimeUtil.today() : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_DAYS - 1L) : from;
        if (start.isAfter(end)) {
            throw new ValidationException("'from' cannot be after 'to'");
        }
        if (DateTimeUtil.daysBetween(start, end) >= MAX_DAYS) {
            throw new ValidationException("A report can cover at most " + MAX_DAYS + " days");
        }

        boolean all = scope.allClients();
        Collection<Long> ids = scope.ids();
        Instant fromTime = DateTimeUtil.startOfDay(start);
        Instant toTime = DateTimeUtil.startOfDay(end.plusDays(1));

        MetricsSummaryResponse totals = reportMapper.toSummary(
                reportQueryRepository.totals(all, ids, campaignId, start, end));
        List<ReportRowResponse> byClient = reportMapper.toClientRows(
                reportQueryRepository.perClient(all, ids, campaignId, start, end));
        List<ReportRowResponse> byCampaign = reportMapper.toCampaignRows(
                reportQueryRepository.perCampaign(all, ids, campaignId, start, end));
        if (byCampaign.size() > MAX_CAMPAIGN_ROWS) {
            byCampaign = byCampaign.subList(0, MAX_CAMPAIGN_ROWS);
        }

        Long shownClientId = clientId;
        if (shownClientId == null && !all && scope.ids().size() == 1 && !scope.ids().contains(-1L)) {
            shownClientId = scope.ids().iterator().next();
        }
        return new ReportPerformanceResponse(
                start,
                end,
                scopeLabel(campaign, shownClientId),
                shownClientId,
                campaignId,
                totals,
                byClient,
                byCampaign,
                reportMapper.toPlatformRows(reportQueryRepository.perPlatform(all, ids, campaignId, start, end)),
                reportMapper.toDayRows(reportQueryRepository.perDay(all, ids, campaignId, start, end)),
                reportMapper.toLeadSummary(
                        reportQueryRepository.leadsByKind(all, ids, campaignId, fromTime, toTime),
                        reportQueryRepository.leadsBySource(all, ids, campaignId, fromTime, toTime)));
    }

    private Campaign findCampaign(Long campaignId, Long clientId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new NotFoundException("Campaign not found"));
        clientAccessService.assertCanAccess(campaign.getClientId());
        if (currentUserService.getRole().isClientRole() && campaign.getStatus() == CampaignStatus.DRAFT) {
            throw new NotFoundException("Campaign not found");
        }
        if (clientId != null && !clientId.equals(campaign.getClientId())) {
            throw new ValidationException("This campaign does not belong to the chosen client");
        }
        return campaign;
    }

    private String scopeLabel(Campaign campaign, Long clientId) {
        if (campaign != null) {
            return campaign.getName();
        }
        if (clientId == null) {
            return "All clients";
        }
        Map<Long, String> names = reportMapper.clientNames(List.of(clientId));
        String name = names.get(clientId);
        return name == null ? "All clients" : name;
    }
}