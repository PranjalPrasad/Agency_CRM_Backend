package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.DashboardActivityResponse;
import com.DM.CRM.dto.responseDto.DashboardApprovalResponse;
import com.DM.CRM.dto.responseDto.DashboardSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportDayRowResponse;
import com.DM.CRM.entity.AuditLog;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.entity.PipelineStage;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.InvoiceStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.StageKind;
import com.DM.CRM.mapper.ReportMapper;
import com.DM.CRM.repository.AuditLogRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.repository.InvoiceRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.repository.PaymentRepository;
import com.DM.CRM.repository.PipelineStageRepository;
import com.DM.CRM.repository.ReportQueryRepository;
import com.DM.CRM.repository.TaskRepository;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.DashboardService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Step 16: Dashboard summary. Read only: it never writes, so it is safe to call on every screen load.
 * Every number is read with the client scope of the caller (Owner: all clients, staff: assigned clients, client users: own client).
 * A role only gets the blocks it may open elsewhere in the app (see "sections" in the answer).
 * Recent activity comes from the audit log, which only the Owner may read.
 */
@Service
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {

    private static final Role[] TASK_ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER, Role.ACCOUNTANT};
    private static final Role[] LEAD_ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN, Role.CLIENT_VIEWER};
    private static final Role[] PERFORMANCE_ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN, Role.CLIENT_VIEWER};
    private static final Role[] BILLING_ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.ACCOUNTANT, Role.CLIENT_ADMIN};
    private static final List<InvoiceStatus> OPEN_INVOICES =
            List.of(InvoiceStatus.SENT, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);
    private static final LocalDate FAR_PAST = LocalDate.of(2000, 1, 1);
    private static final int QUEUE_PER_KIND = 5;
    private static final int QUEUE_SIZE = 8;
    private static final int ACTIVITY_SIZE = 8;
    private static final int TREND_DAYS = 14;

    private final CurrentUserService currentUserService;
    private final ClientScopeResolver clientScopeResolver;
    private final ClientRepository clientRepository;
    private final CampaignRepository campaignRepository;
    private final CreativeRepository creativeRepository;
    private final TaskRepository taskRepository;
    private final LeadRepository leadRepository;
    private final PipelineStageRepository stageRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ReportQueryRepository reportQueryRepository;
    private final AuditLogRepository auditLogRepository;
    private final ReportMapper reportMapper;

    public DashboardServiceImpl(CurrentUserService currentUserService,
                                ClientScopeResolver clientScopeResolver,
                                ClientRepository clientRepository,
                                CampaignRepository campaignRepository,
                                CreativeRepository creativeRepository,
                                TaskRepository taskRepository,
                                LeadRepository leadRepository,
                                PipelineStageRepository stageRepository,
                                InvoiceRepository invoiceRepository,
                                PaymentRepository paymentRepository,
                                ReportQueryRepository reportQueryRepository,
                                AuditLogRepository auditLogRepository,
                                ReportMapper reportMapper) {
        this.currentUserService = currentUserService;
        this.clientScopeResolver = clientScopeResolver;
        this.clientRepository = clientRepository;
        this.campaignRepository = campaignRepository;
        this.creativeRepository = creativeRepository;
        this.taskRepository = taskRepository;
        this.leadRepository = leadRepository;
        this.stageRepository = stageRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.reportQueryRepository = reportQueryRepository;
        this.auditLogRepository = auditLogRepository;
        this.reportMapper = reportMapper;
    }

    @Override
    public DashboardSummaryResponse summary(Long clientId) {
        ClientScope scope = clientScopeResolver.resolve(clientId);
        Role role = currentUserService.getRole();
        boolean all = scope.allClients();
        Collection<Long> ids = scope.ids();
        boolean hideDrafts = role.isClientRole();

        LocalDate today = DateTimeUtil.today();
        LocalDate monthStart = today.withDayOfMonth(1);
        List<String> sections = new ArrayList<>(List.of("campaigns", "approvals"));

        // ---- clients and campaigns (every role)
        long activeClients = clientRepository.search(all, ids, null, EntityStatus.ACTIVE, null, PageRequest.of(0, 1))
                .getTotalElements();
        long activeCampaigns = 0;
        for (Object[] row : campaignRepository.countPerStatus(all, ids, hideDrafts)) {
            if (row[0] == CampaignStatus.ACTIVE) {
                activeCampaigns = (Long) row[1];
            }
        }
        BigDecimal activeBudget = MoneyUtil.round(campaignRepository.sumBudget(all, ids, CampaignStatus.ACTIVE));

        // ---- approval queue (every role): oldest waiting item first
        Pageable oldestFirst = PageRequest.of(0, QUEUE_PER_KIND, Sort.by(Sort.Direction.ASC, "submittedAt"));
        Page<Creative> creatives = creativeRepository.search(all, ids, hideDrafts,
                CreativeStatus.WAITING_FOR_APPROVAL, null, null, null, oldestFirst);
        Page<Campaign> campaigns = campaignRepository.search(all, ids, hideDrafts,
                CampaignStatus.WAITING_FOR_APPROVAL, null, null, oldestFirst);
        List<DashboardApprovalResponse> queue = approvalQueue(creatives.getContent(), campaigns.getContent(), today);

        // ---- performance
        BigDecimal spendThisMonth = MoneyUtil.ZERO;
        List<ReportDayRowResponse> trend = new ArrayList<>();
        if (can(role, PERFORMANCE_ROLES)) {
            sections.add("performance");
            spendThisMonth = MoneyUtil.round(reportQueryRepository.sumSpend(all, ids, monthStart, today));
            LocalDate trendFrom = today.minusDays(TREND_DAYS - 1L);
            trend = reportMapper.fillGaps(
                    reportMapper.toDayRows(reportQueryRepository.perDay(all, ids, null, trendFrom, today)),
                    trendFrom, today);
        }

        // ---- leads
        long leadsThisMonth = 0;
        long openLeads = 0;
        long followUpsDue = 0;
        if (can(role, LEAD_ROLES)) {
            sections.add("leads");
            for (Object[] row : reportQueryRepository.leadsByKind(all, ids, null,
                    DateTimeUtil.startOfDay(monthStart), DateTimeUtil.startOfDay(today.plusDays(1)))) {
                leadsThisMonth += (Long) row[1];
            }
            openLeads = countOpenLeads(all, ids);
            followUpsDue = leadRepository.countFollowUps(all, ids, FAR_PAST, today);
        }

        // ---- tasks (agency staff only: client users never see tasks)
        long openTasks = 0;
        long tasksDueToday = 0;
        long overdueTasks = 0;
        if (can(role, TASK_ROLES)) {
            sections.add("tasks");
            openTasks = taskRepository.countFor(all, ids, null, null, null, true);
            tasksDueToday = taskRepository.countFor(all, ids, null, today, today, true);
            overdueTasks = taskRepository.countFor(all, ids, null, null, today.minusDays(1), true);
        }

        // ---- billing
        BigDecimal outstanding = MoneyUtil.ZERO;
        BigDecimal overdueAmount = MoneyUtil.ZERO;
        long overdueCount = 0;
        BigDecimal invoiced = MoneyUtil.ZERO;
        BigDecimal received = MoneyUtil.ZERO;
        if (can(role, BILLING_ROLES)) {
            sections.add("billing");
            LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());
            outstanding = MoneyUtil.round(invoiceRepository.sumBalance(all, ids, OPEN_INVOICES));
            List<Object[]> overdue = reportQueryRepository.overdueInvoices(all, ids, today);
            if (!overdue.isEmpty()) {
                Object[] row = overdue.get(0);
                overdueAmount = MoneyUtil.round((BigDecimal) row[0]);
                overdueCount = row[1] == null ? 0 : ((Number) row[1]).longValue();
            }
            invoiced = MoneyUtil.round(invoiceRepository.sumInvoiced(all, ids, monthStart, monthEnd));
            received = MoneyUtil.round(paymentRepository.sumReceived(all, ids, monthStart, monthEnd));
        }

        // ---- recent activity (Owner only, the audit log is Owner only)
        List<DashboardActivityResponse> activity = new ArrayList<>();
        if (role == Role.AGENCY_ADMIN) {
            sections.add("activity");
            activity = recentActivity(clientId);
        }

        return new DashboardSummaryResponse(
                today, sections,
                activeClients, activeCampaigns, activeBudget,
                spendThisMonth, leadsThisMonth, openLeads, followUpsDue,
                creatives.getTotalElements(), campaigns.getTotalElements(),
                openTasks, tasksDueToday, overdueTasks,
                outstanding, overdueAmount, overdueCount, invoiced, received,
                trend, queue, activity);
    }

    // ------------------------------------------------------------------ helpers

    private static boolean can(Role role, Role[] allowed) {
        return Arrays.asList(allowed).contains(role);
    }

    /** Open leads = leads that sit in a stage of kind OPEN. Test leads are not counted (see LeadRepository). */
    private long countOpenLeads(boolean all, Collection<Long> ids) {
        Set<Long> openStageIds = new HashSet<>();
        for (PipelineStage stage : stageRepository.findAllByOrderBySortOrderAsc()) {
            if (stage.getKind() == StageKind.OPEN) {
                openStageIds.add(stage.getId());
            }
        }
        long open = 0;
        for (Object[] row : leadRepository.countPerStage(all, ids)) {
            if (openStageIds.contains((Long) row[0])) {
                open += (Long) row[1];
            }
        }
        return open;
    }

    private List<DashboardApprovalResponse> approvalQueue(List<Creative> creatives, List<Campaign> campaigns, LocalDate today) {
        Set<Long> clientIds = new HashSet<>();
        for (Creative creative : creatives) {
            clientIds.add(creative.getClientId());
        }
        for (Campaign campaign : campaigns) {
            clientIds.add(campaign.getClientId());
        }
        Map<Long, String> names = reportMapper.clientNames(clientIds);

        List<DashboardApprovalResponse> items = new ArrayList<>();
        for (Creative creative : creatives) {
            items.add(new DashboardApprovalResponse("CREATIVE", creative.getId(), creative.getClientId(),
                    names.get(creative.getClientId()), creative.getTitle(), creative.getSubmittedAt(),
                    daysWaiting(creative.getSubmittedAt(), today)));
        }
        for (Campaign campaign : campaigns) {
            items.add(new DashboardApprovalResponse("CAMPAIGN", campaign.getId(), campaign.getClientId(),
                    names.get(campaign.getClientId()), campaign.getName(), campaign.getSubmittedAt(),
                    daysWaiting(campaign.getSubmittedAt(), today)));
        }
        items.sort(Comparator.comparing(DashboardApprovalResponse::submittedAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return items.size() > QUEUE_SIZE ? new ArrayList<>(items.subList(0, QUEUE_SIZE)) : items;
    }

    private long daysWaiting(Instant submittedAt, LocalDate today) {
        if (submittedAt == null) {
            return 0;
        }
        return Math.max(0, DateTimeUtil.daysBetween(DateTimeUtil.toLocalDate(submittedAt), today));
    }

    private List<DashboardActivityResponse> recentActivity(Long clientId) {
        Pageable newestFirst = PageRequest.of(0, ACTIVITY_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        List<AuditLog> rows = auditLogRepository.search(null, null, clientId, null, null, newestFirst).getContent();
        Set<Long> clientIds = new HashSet<>();
        for (AuditLog row : rows) {
            if (row.getClientId() != null) {
                clientIds.add(row.getClientId());
            }
        }
        Map<Long, String> names = reportMapper.clientNames(clientIds);
        List<DashboardActivityResponse> result = new ArrayList<>();
        for (AuditLog row : rows) {
            result.add(new DashboardActivityResponse(row.getId(), row.getCategory().getLabel(), row.getClientId(),
                    row.getClientId() == null ? null : names.get(row.getClientId()),
                    row.getActorName(), row.getText(), row.getCreatedAt()));
        }
        return result;
    }
}