package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.CampaignCreativesRequest;
import com.DM.CRM.dto.requestDto.CampaignDecisionRequest;
import com.DM.CRM.dto.requestDto.CampaignRequest;
import com.DM.CRM.dto.requestDto.CampaignUpdateRequest;
import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.CampaignDetailResponse;
import com.DM.CRM.dto.responseDto.CampaignResponse;
import com.DM.CRM.dto.responseDto.CampaignStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.AdAccount;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.CampaignCreative;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.Creative;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.CampaignMapper;
import com.DM.CRM.repository.AdAccountRepository;
import com.DM.CRM.repository.CampaignCreativeRepository;
import com.DM.CRM.repository.CampaignMetricRepository;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.CampaignService;
import com.DM.CRM.service.CreativeService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.CampaignStateMachine;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Step 12: campaigns, from Draft to Scheduled.
 * Rule order: role check, client access check, work, audit, notification.
 * Golden rule: a campaign only moves forward while every creative it uses is Approved. A creative that became
 * Outdated after a price change therefore blocks submit, approve, schedule (and later publish and resume).
 * Client users never see drafts. Status changes go through CampaignStateMachine only.
 */
@Service
@Transactional
public class CampaignServiceImpl implements CampaignService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final Role[] CAN_DECIDE = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN};
    private static final LocalDate FAR_PAST = LocalDate.of(2000, 1, 1);
    private static final LocalDate FAR_FUTURE = LocalDate.of(2100, 12, 31);

    private final CampaignRepository campaignRepository;
    private final CampaignCreativeRepository campaignCreativeRepository;
    private final CampaignMetricRepository metricRepository;
    private final CreativeRepository creativeRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final UserClientAccessRepository userClientAccessRepository;
    private final AdAccountRepository adAccountRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final CampaignMapper campaignMapper;
    private final CreativeService creativeService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public CampaignServiceImpl(CampaignRepository campaignRepository,
                               CampaignCreativeRepository campaignCreativeRepository,
                               CampaignMetricRepository metricRepository,
                               CreativeRepository creativeRepository,
                               ClientRepository clientRepository,
                               UserRepository userRepository,
                               UserClientAccessRepository userClientAccessRepository,
                               AdAccountRepository adAccountRepository,
                               CurrentUserService currentUserService,
                               ClientAccessService clientAccessService,
                               ClientScopeResolver clientScopeResolver,
                               CampaignMapper campaignMapper,
                               CreativeService creativeService,
                               AuditService auditService,
                               NotificationService notificationService) {
        this.campaignRepository = campaignRepository;
        this.campaignCreativeRepository = campaignCreativeRepository;
        this.metricRepository = metricRepository;
        this.creativeRepository = creativeRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.userClientAccessRepository = userClientAccessRepository;
        this.adAccountRepository = adAccountRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.campaignMapper = campaignMapper;
        this.creativeService = creativeService;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    // ------------------------------------------------------------------ reads

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CampaignResponse> list(Long clientId, CampaignStatus status, Platform platform, String q,
                                               String sort, int page, int size) {
        ClientScope scope = clientScopeResolver.resolve(clientId);
        boolean hideDrafts = currentUserService.getRole().isClientRole();
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sortOf(sort));
        Page<Campaign> result = campaignRepository.search(scope.allClients(), scope.ids(), hideDrafts, status, platform,
                blankToNull(q), pageable);
        return PageResponse.of(campaignMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignStatsResponse stats(Long clientId) {
        ClientScope scope = clientScopeResolver.resolve(clientId);
        boolean hideDrafts = currentUserService.getRole().isClientRole();
        Map<CampaignStatus, Long> counts = new HashMap<>();
        long total = 0;
        for (Object[] row : campaignRepository.countPerStatus(scope.allClients(), scope.ids(), hideDrafts)) {
            counts.put((CampaignStatus) row[0], (Long) row[1]);
            total += (Long) row[1];
        }
        BigDecimal activeBudget = campaignRepository.sumBudget(scope.allClients(), scope.ids(), CampaignStatus.ACTIVE);
        BigDecimal totalSpend = metricRepository.totalSpend(scope.allClients(), scope.ids());
        return new CampaignStatsResponse(
                total,
                counts.getOrDefault(CampaignStatus.DRAFT, 0L),
                counts.getOrDefault(CampaignStatus.WAITING_FOR_APPROVAL, 0L),
                counts.getOrDefault(CampaignStatus.APPROVED, 0L),
                counts.getOrDefault(CampaignStatus.SCHEDULED, 0L),
                counts.getOrDefault(CampaignStatus.ACTIVE, 0L),
                counts.getOrDefault(CampaignStatus.PAUSED, 0L),
                counts.getOrDefault(CampaignStatus.COMPLETED, 0L),
                MoneyUtil.round(activeBudget),
                MoneyUtil.round(totalSpend));
    }

    @Override
    @Transactional(readOnly = true)
    public CampaignDetailResponse get(Long id) {
        return detail(findCampaign(id));
    }

    // ------------------------------------------------------------------ writes

    @Override
    public CampaignResponse create(CampaignRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(request.clientId());

        Long clientId = request.clientId();
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        String name = request.name().trim();
        if (campaignRepository.existsByClientIdAndNameIgnoreCase(clientId, name)) {
            throw new ConflictException("This client already has a campaign with this name");
        }
        checkDates(request.startDate(), request.endDate());
        checkOwner(clientId, request.ownerUserId());
        checkAdAccount(clientId, request.platform(), request.adAccountId());

        Campaign campaign = new Campaign();
        campaign.setClientId(clientId);
        campaign.setName(name);
        campaign.setPlatform(request.platform());
        campaign.setObjective(blankToNull(request.objective()));
        campaign.setStatus(CampaignStatus.DRAFT);
        campaign.setBudget(MoneyUtil.round(request.budget()));
        campaign.setStartDate(request.startDate());
        campaign.setEndDate(request.endDate());
        campaign.setOwnerUserId(request.ownerUserId());
        campaign.setAdAccountId(request.adAccountId());
        campaign.setNotes(blankToNull(request.notes()));
        Campaign saved = campaignRepository.save(campaign);

        if (request.creativeIds() != null && !request.creativeIds().isEmpty()) {
            replaceCreatives(saved, request.creativeIds());
        }
        auditService.record(AuditCategory.CAMPAIGN_EDIT, clientId, saved.getId(),
                "Created campaign " + saved.getName() + " on " + saved.getPlatform().getLabel()
                        + ", budget " + saved.getBudget() + ", " + saved.getStartDate() + " to " + saved.getEndDate());
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignResponse update(Long id, CampaignUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        Long clientId = campaign.getClientId();

        String name = request.name().trim();
        if (!name.equalsIgnoreCase(campaign.getName())
                && campaignRepository.existsByClientIdAndNameIgnoreCaseAndIdNot(clientId, name, id)) {
            throw new ConflictException("This client already has a campaign with this name");
        }
        checkOwner(clientId, request.ownerUserId());

        BigDecimal budget = MoneyUtil.round(request.budget());
        List<String> changes = new ArrayList<>();
        boolean termsChanged = false;
        if (campaign.getPlatform() != request.platform()) {
            changes.add("platform " + campaign.getPlatform().getLabel() + " to " + request.platform().getLabel());
            termsChanged = true;
        }
        if (campaign.getBudget().compareTo(budget) != 0) {
            changes.add("budget " + campaign.getBudget() + " to " + budget);
            termsChanged = true;
        }
        if (!campaign.getStartDate().equals(request.startDate())) {
            changes.add("start " + campaign.getStartDate() + " to " + request.startDate());
            termsChanged = true;
        }
        if (!campaign.getEndDate().equals(request.endDate())) {
            changes.add("end " + campaign.getEndDate() + " to " + request.endDate());
            termsChanged = true;
        }
        if (!Objects.equals(campaign.getAdAccountId(), request.adAccountId())) {
            changes.add("ad account changed");
            termsChanged = true;
        }

        boolean needsReapproval = false;
        if (termsChanged) {
            CampaignStatus status = campaign.getStatus();
            if (status != CampaignStatus.DRAFT && status != CampaignStatus.APPROVED && status != CampaignStatus.SCHEDULED) {
                throw new ConflictException("Platform, budget, dates and ad account cannot change while the campaign is "
                        + status.getLabel());
            }
            checkDates(request.startDate(), request.endDate());
            checkAdAccount(clientId, request.platform(), request.adAccountId());
            campaign.setPlatform(request.platform());
            campaign.setBudget(budget);
            campaign.setStartDate(request.startDate());
            campaign.setEndDate(request.endDate());
            campaign.setAdAccountId(request.adAccountId());
            needsReapproval = status != CampaignStatus.DRAFT;
        }
        campaign.setName(name);
        campaign.setObjective(blankToNull(request.objective()));
        campaign.setOwnerUserId(request.ownerUserId());
        campaign.setNotes(blankToNull(request.notes()));
        if (needsReapproval) {
            move(campaign, CampaignStatus.WAITING_FOR_APPROVAL);
            campaign.setSubmittedAt(Instant.now());
            campaign.setDecidedByName(null);
            campaign.setDecidedAt(null);
        }
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, clientId, saved.getId(),
                "Updated campaign " + saved.getName() + (changes.isEmpty() ? "" : ": " + String.join(", ", changes))
                        + (needsReapproval ? ". Sent back for client approval" : ""));
        if (needsReapproval) {
            notificationService.notifyClient(clientId, notice(NotificationType.APPROVAL,
                    "Campaign waiting for your approval again",
                    saved.getName() + ": " + String.join(", ", changes), saved));
        }
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignDetailResponse setCreatives(Long id, CampaignCreativesRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() == CampaignStatus.WAITING_FOR_APPROVAL || campaign.getStatus() == CampaignStatus.COMPLETED) {
            throw new ConflictException("Creatives cannot change while the campaign is " + campaign.getStatus().getLabel());
        }
        replaceCreatives(campaign, request.creativeIds());
        auditService.record(AuditCategory.CAMPAIGN_EDIT, campaign.getClientId(), campaign.getId(),
                "Changed the creatives of campaign " + campaign.getName() + " (now "
                        + campaignCreativeRepository.findByCampaignId(id).size() + ")");
        return detail(campaign);
    }

    @Override
    public CampaignResponse submitForApproval(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.DRAFT) {
            throw new ConflictException("Only a draft can be sent for approval. Current status: "
                    + campaign.getStatus().getLabel());
        }
        List<Long> creativeIds = creativeIdsOf(campaign);
        if (creativeIds.isEmpty()) {
            throw new ValidationException("Attach at least one approved creative before sending the campaign for approval");
        }
        creativeService.assertApprovedForPublish(campaign.getClientId(), creativeIds);
        assertNotEnded(campaign);

        move(campaign, CampaignStatus.WAITING_FOR_APPROVAL);
        campaign.setSubmittedAt(Instant.now());
        campaign.setDecidedByName(null);
        campaign.setDecidedAt(null);
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Sent campaign " + saved.getName() + " for client approval");
        notificationService.notifyClient(saved.getClientId(), notice(NotificationType.APPROVAL,
                "Campaign waiting for your approval",
                saved.getName() + ", budget " + saved.getBudget() + ", " + saved.getStartDate() + " to " + saved.getEndDate(),
                saved));
        return campaignMapper.toResponse(saved);
    }

    @Override
    public CampaignResponse approve(Long id, CampaignDecisionRequest request) {
        return decide(id, request, true);
    }

    @Override
    public CampaignResponse requestChanges(Long id, CampaignDecisionRequest request) {
        return decide(id, request, false);
    }

    @Override
    public CampaignResponse schedule(Long id) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.APPROVED) {
            throw new ConflictException("Only an approved campaign can be scheduled. Current status: "
                    + campaign.getStatus().getLabel());
        }
        if (campaign.getStartDate().isBefore(DateTimeUtil.today())) {
            throw new ValidationException("The start date is in the past. Publish the campaign now instead");
        }
        if (campaign.getPlatform() == Platform.META && campaign.getAdAccountId() == null) {
            throw new ValidationException("Choose a connected Meta ad account before scheduling");
        }
        creativeService.assertApprovedForPublish(campaign.getClientId(), creativeIdsOf(campaign));

        move(campaign, CampaignStatus.SCHEDULED);
        Campaign saved = campaignRepository.save(campaign);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Scheduled campaign " + saved.getName() + " to start on " + saved.getStartDate());
        return campaignMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ approval

    private CampaignResponse decide(Long id, CampaignDecisionRequest request, boolean approve) {
        currentUserService.assertAnyRole(CAN_DECIDE);

        Campaign campaign = findCampaign(id);
        if (campaign.getStatus() != CampaignStatus.WAITING_FOR_APPROVAL) {
            throw new ConflictException("Only a campaign that is waiting for approval can get a decision. Current status: "
                    + campaign.getStatus().getLabel());
        }
        String comment = request == null ? null : blankToNull(request.comment());
        if (!approve && comment == null) {
            throw new ValidationException("Write what must be changed");
        }
        // Agency staff may record a decision the client gave outside the CRM. They must name the client person.
        boolean byAgency = currentUserService.getRole().isStaff();
        String decidedBy;
        if (byAgency) {
            decidedBy = request == null ? null : blankToNull(request.decidedByName());
            if (decidedBy == null) {
                throw new ValidationException("Enter the name of the client person who gave this decision");
            }
        } else {
            decidedBy = currentUserName();
        }

        if (approve) {
            // a price change may have made a creative Outdated while the client was deciding
            creativeService.assertApprovedForPublish(campaign.getClientId(), creativeIdsOf(campaign));
            assertNotEnded(campaign);
            move(campaign, CampaignStatus.APPROVED);
            campaign.setDecidedByName(decidedBy);
            campaign.setDecidedAt(Instant.now());
        } else {
            move(campaign, CampaignStatus.DRAFT);
            campaign.setDecidedByName(null);
            campaign.setDecidedAt(null);
        }
        campaign.setSubmittedAt(null);
        Campaign saved = campaignRepository.save(campaign);

        String verb = approve ? "approved" : "asked for changes on";
        auditService.record(AuditCategory.APPROVAL, saved.getClientId(), saved.getId(),
                "Client " + verb + " campaign " + saved.getName() + " (" + decidedBy + ")"
                        + (byAgency ? ". Recorded by agency staff" : "") + (comment == null ? "" : ". Comment: " + comment));
        notificationService.notifyAgencyTeam(saved.getClientId(), notice(NotificationType.RESPONSE,
                (approve ? "Campaign approved: " : "Changes requested: ") + saved.getName(),
                decidedBy + (comment == null ? "" : ": " + cut(comment, 300)), saved));
        return campaignMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ helpers

    /**
     * Makes the list of creatives exactly this list. In Draft any creative of the client may be chosen.
     * After Draft the whole new list must be Approved (this also rejects an empty list).
     * creatives.campaign_id is kept in step so the Creatives screen can filter by campaign.
     */
    private void replaceCreatives(Campaign campaign, List<Long> creativeIds) {
        Long clientId = campaign.getClientId();
        Set<Long> wanted = new LinkedHashSet<>(creativeIds == null ? List.of() : creativeIds);
        if (!wanted.isEmpty()) {
            List<Creative> found = creativeRepository.findByClientIdAndIdIn(clientId, wanted);
            if (found.size() != wanted.size()) {
                throw new ValidationException("A creative was not found for this client");
            }
        }
        if (campaign.getStatus() != CampaignStatus.DRAFT) {
            creativeService.assertApprovedForPublish(clientId, wanted);
        }
        Set<Long> existing = new LinkedHashSet<>(creativeIdsOf(campaign));
        Set<Long> toRemove = new LinkedHashSet<>(existing);
        toRemove.removeAll(wanted);
        Set<Long> toAdd = new LinkedHashSet<>(wanted);
        toAdd.removeAll(existing);

        if (!toRemove.isEmpty()) {
            campaignCreativeRepository.deleteByCampaignIdAndCreativeIdIn(campaign.getId(), toRemove);
            for (Creative creative : creativeRepository.findByClientIdAndIdIn(clientId, toRemove)) {
                if (campaign.getId().equals(creative.getCampaignId())) {
                    creative.setCampaignId(null);
                    creativeRepository.save(creative);
                }
            }
        }
        if (!toAdd.isEmpty()) {
            for (Creative creative : creativeRepository.findByClientIdAndIdIn(clientId, toAdd)) {
                CampaignCreative link = new CampaignCreative();
                link.setClientId(clientId);
                link.setCampaignId(campaign.getId());
                link.setCreativeId(creative.getId());
                campaignCreativeRepository.save(link);
                creative.setCampaignId(campaign.getId());
                creativeRepository.save(creative);
            }
        }
    }

    private List<Long> creativeIdsOf(Campaign campaign) {
        List<Long> ids = new ArrayList<>();
        for (CampaignCreative link : campaignCreativeRepository.findByCampaignId(campaign.getId())) {
            ids.add(link.getCreativeId());
        }
        return ids;
    }

    private CampaignDetailResponse detail(Campaign campaign) {
        return new CampaignDetailResponse(
                campaignMapper.toResponse(campaign),
                campaignMapper.toCreativeResponses(campaign.getId()),
                campaignMapper.summarize(metricRepository.findRange(campaign.getId(), FAR_PAST, FAR_FUTURE)));
    }

    private void move(Campaign campaign, CampaignStatus to) {
        CampaignStateMachine.assertCanMove(campaign.getStatus(), to);
        campaign.setStatus(to);
    }

    private void checkDates(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new ValidationException("The end date cannot be before the start date");
        }
        if (end.isBefore(DateTimeUtil.today())) {
            throw new ValidationException("The end date is in the past");
        }
    }

    private void assertNotEnded(Campaign campaign) {
        if (campaign.getEndDate().isBefore(DateTimeUtil.today())) {
            throw new ValidationException("The end date has passed. Change the dates first");
        }
    }

    private void checkOwner(Long clientId, Long userId) {
        if (userId == null) {
            return;
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new ValidationException("Campaign owner not found"));
        if (user.getStatus() != EntityStatus.ACTIVE || !user.getRole().isStaff()) {
            throw new ValidationException("The campaign owner must be an active agency team member");
        }
        if (user.getRole() != Role.AGENCY_ADMIN) {
            Client client = clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
            boolean works = userClientAccessRepository.existsByUserIdAndClientId(userId, clientId)
                    || userId.equals(client.getManagerUserId());
            if (!works) {
                throw new ValidationException("The campaign owner is not assigned to this client");
            }
        }
    }

    private void checkAdAccount(Long clientId, Platform platform, Long adAccountId) {
        if (adAccountId == null) {
            return;
        }
        AdAccount account = adAccountRepository.findById(adAccountId)
                .orElseThrow(() -> new ValidationException("Ad account not found"));
        if (!account.getClientId().equals(clientId)) {
            throw new ValidationException("The ad account belongs to another client");
        }
        if (platform != Platform.META_GOOGLE && account.getPlatform() != platform) {
            throw new ValidationException("The ad account is for " + account.getPlatform().getLabel()
                    + ", not " + platform.getLabel());
        }
    }

    /** Loads the campaign, checks client access, and hides drafts from client users. */
    private Campaign findCampaign(Long id) {
        Campaign campaign = campaignRepository.findById(id).orElseThrow(() -> new NotFoundException("Campaign not found"));
        clientAccessService.assertCanAccess(campaign.getClientId());
        if (currentUserService.getRole().isClientRole() && campaign.getStatus() == CampaignStatus.DRAFT) {
            throw new NotFoundException("Campaign not found");
        }
        return campaign;
    }

    private String currentUserName() {
        return userRepository.findById(currentUserService.getUserId()).map(User::getFullName).orElse("Unknown");
    }

    private NotificationRequest notice(NotificationType type, String title, String message, Campaign campaign) {
        return new NotificationRequest(type, cut(title, 150), cut(message, 500), campaign.getId(),
                "campaigns.html?id=" + campaign.getId());
    }

    private Sort sortOf(String sort) {
        String key = sort == null ? "new" : sort.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "old" -> Sort.by("id").ascending();
            case "name" -> Sort.by("name").ascending();
            case "budget" -> Sort.by("budget").descending();
            case "start" -> Sort.by("startDate").descending();
            default -> Sort.by("id").descending();
        };
    }

    private static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}