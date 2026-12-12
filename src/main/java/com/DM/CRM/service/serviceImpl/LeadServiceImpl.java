package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ClientRequest;
import com.DM.CRM.dto.requestDto.LeadActivityRequest;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.service.ClientService;
import com.DM.CRM.dto.requestDto.LeadOwnerRequest;
import com.DM.CRM.dto.requestDto.LeadRequest;
import com.DM.CRM.dto.requestDto.LeadStatusRequest;
import com.DM.CRM.dto.requestDto.LeadUpdateRequest;
import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.LeadDetailResponse;
import com.DM.CRM.dto.responseDto.LeadResponse;
import com.DM.CRM.dto.responseDto.LeadStageCountResponse;
import com.DM.CRM.dto.responseDto.LeadStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.ActivityRule;
import com.DM.CRM.entity.Lead;
import com.DM.CRM.entity.LeadActivity;
import com.DM.CRM.entity.PipelineStage;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.ActivityOutcome;
import com.DM.CRM.enums.ActivityType;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.LeadSource;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.StageKind;
import com.DM.CRM.event.LeadReceivedEvent;
import com.DM.CRM.event.MetaLeadReceivedEvent;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.LeadMapper;
import com.DM.CRM.repository.ActivityRuleRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.LeadActivityRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.repository.PipelineStageRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.LeadDraft;
import com.DM.CRM.service.LeadFactory;
import com.DM.CRM.service.LeadService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.LeadFields;
import com.DM.CRM.util.LeadScoreCalculator;
import com.DM.CRM.util.PhoneUtil;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Step 13: leads.
 * Rule order: role check, client access check, work, timeline line, audit, notification.
 * Follow-up chain: every call, message or meeting sets the next follow-up date from the rule of its type
 * (an unanswered attempt counts towards the attempt limit, an answer resets it). The limit blocks more
 * unanswered attempts until the lead answers or the stage changes. The score is recalculated after every change.
 * Client users can read leads but never the internal timeline.
 */
@Service
@Transactional
public class LeadServiceImpl implements LeadService {

    private static final Role[] CAN_EDIT = {Role.OWNER, Role.MANAGER, Role.ADS_MANAGER};
    private static final Role[] CAN_ASSIGN = {Role.OWNER, Role.MANAGER};
    private static final LocalDate FAR_PAST = LocalDate.of(2000, 1, 1);

    private final LeadRepository leadRepository;
    private final LeadActivityRepository activityRepository;
    private final PipelineStageRepository stageRepository;
    private final ActivityRuleRepository ruleRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final LeadFactory leadFactory;
    private final LeadMapper leadMapper;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final ClientService clientService;

    public LeadServiceImpl(LeadRepository leadRepository,
                           LeadActivityRepository activityRepository,
                           PipelineStageRepository stageRepository,
                           ActivityRuleRepository ruleRepository,
                           ClientRepository clientRepository,
                           UserRepository userRepository,
                           CurrentUserService currentUserService,
                           ClientAccessService clientAccessService,
                           ClientScopeResolver clientScopeResolver,
                           LeadFactory leadFactory,
                           LeadMapper leadMapper,
                           AuditService auditService,
                           NotificationService notificationService,
                           ApplicationEventPublisher eventPublisher,
                           ClientService clientService) {
        this.leadRepository = leadRepository;
        this.activityRepository = activityRepository;
        this.stageRepository = stageRepository;
        this.ruleRepository = ruleRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.leadFactory = leadFactory;
        this.leadMapper = leadMapper;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.clientService = clientService;
    }

    // ------------------------------------------------------------------ reads

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LeadResponse> list(Long clientId, Long campaignId, Long stageId, Long ownerUserId, LeadSource source,
                                           boolean dueOnly, String q, String sort, int page, int size) {
        ClientScope scope = clientScopeResolver.resolve(clientId);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), sortOf(sort));
        Page<Lead> result = leadRepository.search(scope.allClients(), scope.ids(), true, campaignId, stageId, ownerUserId,
                source, dueOnly, DateTimeUtil.today(), blankToNull(q), pageable);
        return PageResponse.of(leadMapper.toResponses(result.getContent()), result);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadStatsResponse stats(Long clientId) {
        ClientScope scope = clientScopeResolver.resolve(clientId);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : leadRepository.countPerStage(scope.allClients(), scope.ids())) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        long total = 0;
        long open = 0;
        long won = 0;
        long lost = 0;
        List<LeadStageCountResponse> stages = new ArrayList<>();
        for (PipelineStage stage : stageRepository.findAllByOrderBySortOrderAsc()) {
            long count = counts.getOrDefault(stage.getId(), 0L);
            total += count;
            if (stage.getKind() == StageKind.OPEN) {
                open += count;
            } else if (stage.getKind() == StageKind.WON) {
                won += count;
            } else {
                lost += count;
            }
            stages.add(new LeadStageCountResponse(stage.getId(), stage.getName(), stage.getKind(), count));
        }
        LocalDate today = DateTimeUtil.today();
        long dueToday = leadRepository.countFollowUps(scope.allClients(), scope.ids(), today, today);
        long overdue = leadRepository.countFollowUps(scope.allClients(), scope.ids(), FAR_PAST, today.minusDays(1));
        return new LeadStatsResponse(total, open, won, lost, dueToday, overdue, stages);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadDetailResponse get(Long id) {
        return detail(findLead(id));
    }

    // ------------------------------------------------------------------ writes

    @Override
    public LeadResponse create(LeadRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(request.clientId());

        Long clientId = request.clientId();
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        leadFactory.checkCampaign(clientId, request.campaignId());
        String phone = PhoneUtil.normalize(request.phone());
        String email = blankToNull(request.email());
        checkContact(phone, email);
        if (phone != null && leadRepository.existsByClientIdAndPhone(clientId, phone)) {
            throw new ConflictException("This client already has a lead with this phone number");
        }
        Long ownerId = request.ownerUserId() != null ? request.ownerUserId() : defaultOwner(clientId);
        if (ownerId != null) {
            leadFactory.checkOwner(clientId, ownerId);
        }
        Lead saved = leadFactory.create(new LeadDraft(clientId, request.campaignId(), null, null, request.name().trim(),
                phone, email, request.city(), LeadSource.MANUAL, ownerId, Instant.now(), request.notes(), false));
        systemLine(saved, "Lead added by hand");
        if (ownerId != null && !ownerId.equals(currentUserService.getUserId())) {
            eventPublisher.publishEvent(new LeadReceivedEvent(saved.getId(), clientId, ownerId, saved.getName(),
                    LeadSource.MANUAL, null, false));
        }
        return leadMapper.toResponse(saved);
    }

    @Override
    public LeadResponse update(Long id, LeadUpdateRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Lead lead = findLead(id);
        Long clientId = lead.getClientId();
        leadFactory.checkCampaign(clientId, request.campaignId());
        String phone = PhoneUtil.normalize(request.phone());
        String email = blankToNull(request.email());
        checkContact(phone, email);
        if (phone != null && leadRepository.existsByClientIdAndPhoneAndIdNot(clientId, phone, id)) {
            throw new ConflictException("This client already has another lead with this phone number");
        }
        lead.setCampaignId(request.campaignId());
        lead.setName(LeadFactory.cut(request.name().trim(), 150));
        lead.setPhone(phone);
        lead.setEmail(LeadFactory.cut(email, 150));
        lead.setCity(LeadFactory.cut(blankToNull(request.city()), 100));
        lead.setNotes(LeadFactory.cut(blankToNull(request.notes()), 500));
        lead.setScore(LeadScoreCalculator.compute(lead, kindOf(lead.getStageId())));
        return leadMapper.toResponse(leadRepository.save(lead));
    }

    @Override
    public LeadResponse changeStage(Long id, LeadStatusRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Lead lead = findLead(id);
        PipelineStage target = stageRepository.findById(request.stageId())
                .orElseThrow(() -> new ValidationException("Stage not found"));
        if (!target.isActive()) {
            throw new ValidationException("The stage " + target.getName() + " is not active");
        }
        if (lead.getStageId().equals(target.getId())) {
            return leadMapper.toResponse(lead);
        }
        PipelineStage old = stageRepository.findById(lead.getStageId()).orElse(null);
        String reason = blankToNull(request.lostReason());
        if (target.getKind() == StageKind.LOST) {
            if (reason == null) {
                throw new ValidationException("Write why the lead was lost");
            }
            lead.setLostReason(LeadFactory.cut(reason, 200));
        } else {
            lead.setLostReason(null);
        }
        if (target.getKind() != StageKind.OPEN) {
            lead.setNextFollowUpDate(null);
        }
        lead.setStageId(target.getId());
        lead.setLastActivityAt(Instant.now());
        lead.setScore(LeadScoreCalculator.compute(lead, target.getKind()));
        Lead saved = leadRepository.save(lead);

        String text = "Stage changed from " + (old == null ? "?" : old.getName()) + " to " + target.getName()
                + (target.getKind() == StageKind.LOST ? ". Reason: " + reason : "");
        systemLine(saved, text);
        if (target.getKind() != StageKind.OPEN) {
            auditService.record(AuditCategory.LEAD, saved.getClientId(), saved.getId(),
                    "Lead " + saved.getName() + " marked " + target.getKind().getLabel()
                            + (target.getKind() == StageKind.LOST ? ". Reason: " + reason : ""));
        }
        return leadMapper.toResponse(saved);
    }

    @Override
    public ClientResponse convertToClient(Long id) {
        currentUserService.assertAnyRole(Role.OWNER);

        Lead lead = findLead(id);
        if (lead.getConvertedClientId() != null) {
            throw new ConflictException("This lead is already a client");
        }
        Long managerId = lead.getOwnerUserId() == null ? null : userRepository.findById(lead.getOwnerUserId())
                .filter(user -> user.getRole().isStaff()).map(User::getId).orElse(null);

        // ClientService checks for a duplicate name and writes the client audit line
        ClientResponse client = clientService.create(new ClientRequest(LeadFactory.cut(lead.getName(), 150), null,
                LeadFactory.cut(lead.getName(), 120), lead.getPhone(), lead.getEmail(), null, null, null,
                LeadFactory.cut(lead.getCity(), 80), null, null, null, managerId, null));

        stageRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(stage -> stage.getKind() == StageKind.WON).findFirst()
                .ifPresent(stage -> lead.setStageId(stage.getId()));
        lead.setConvertedClientId(client.id());
        lead.setLostReason(null);
        lead.setNextFollowUpDate(null);
        lead.setLastActivityAt(Instant.now());
        lead.setScore(LeadScoreCalculator.compute(lead, kindOf(lead.getStageId())));
        Lead saved = leadRepository.save(lead);

        systemLine(saved, "Converted to client " + client.name());
        auditService.record(AuditCategory.LEAD, saved.getClientId(), saved.getId(),
                "Lead " + saved.getName() + " converted to a client");
        return client;
    }

    @Override
    public LeadResponse changeOwner(Long id, LeadOwnerRequest request) {
        currentUserService.assertAnyRole(CAN_ASSIGN);

        Lead lead = findLead(id);
        User newOwner = leadFactory.checkOwner(lead.getClientId(), request.ownerUserId());
        if (newOwner.getId().equals(lead.getOwnerUserId())) {
            return leadMapper.toResponse(lead);
        }
        String oldName = lead.getOwnerUserId() == null ? "nobody"
                : userRepository.findById(lead.getOwnerUserId()).map(User::getFullName).orElse("unknown");
        lead.setOwnerUserId(newOwner.getId());
        Lead saved = leadRepository.save(lead);

        systemLine(saved, "Owner changed from " + oldName + " to " + newOwner.getFullName());
        auditService.record(AuditCategory.LEAD, saved.getClientId(), saved.getId(),
                "Lead " + saved.getName() + " reassigned from " + oldName + " to " + newOwner.getFullName());
        if (!newOwner.getId().equals(currentUserService.getUserId())) {
            notificationService.notifyUser(newOwner.getId(), saved.getClientId(), notice("Lead assigned to you",
                    saved.getName(), saved));
        }
        return leadMapper.toResponse(saved);
    }

    @Override
    public LeadDetailResponse addActivity(Long id, LeadActivityRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Lead lead = findLead(id);
        StageKind kind = kindOf(lead.getStageId());
        if (kind != StageKind.OPEN) {
            throw new ConflictException("This lead is " + kind.getLabel() + ". Move it back to an open stage first");
        }
        ActivityType type = request.type();
        if (type == ActivityType.SYSTEM) {
            throw new ValidationException("This type is only for lines the app writes itself");
        }
        boolean isNote = type == ActivityType.NOTE;
        ActivityOutcome outcome = isNote ? null : request.outcome();
        String note = blankToNull(request.note());
        if (isNote && note == null) {
            throw new ValidationException("Write the note");
        }
        if (!isNote && outcome == null) {
            throw new ValidationException("Choose the result of the " + type.getLabel().toLowerCase(Locale.ROOT));
        }
        LocalDate today = DateTimeUtil.today();
        LocalDate explicit = request.nextFollowUpDate();
        if (explicit != null && explicit.isBefore(today)) {
            throw new ValidationException("The follow-up date is in the past");
        }

        LocalDate follow = lead.getNextFollowUpDate();
        boolean limitReached = false;
        if (isNote) {
            if (explicit != null) {
                follow = explicit;
            }
        } else {
            ActivityRule rule = ruleRepository.findByActivityType(type).orElse(null);
            if (outcome.isUnanswered()) {
                if (rule != null && lead.getAttempts() >= rule.getMaxAttempts()) {
                    throw new ConflictException("Attempt limit reached (" + rule.getMaxAttempts()
                            + " unanswered). Change the stage, or log it when the lead answers");
                }
                lead.setAttempts(lead.getAttempts() + 1);
                limitReached = rule != null && lead.getAttempts() >= rule.getMaxAttempts();
            } else {
                lead.setAttempts(0);
                lead.setContactCount(lead.getContactCount() + 1);
                if (outcome == ActivityOutcome.INTERESTED) {
                    lead.setInterested(true);
                } else if (outcome == ActivityOutcome.NOT_INTERESTED) {
                    lead.setInterested(false);
                }
            }
            if (explicit != null) {
                follow = explicit;
            } else if (outcome == ActivityOutcome.NOT_INTERESTED || limitReached) {
                follow = null;
            } else if (rule != null) {
                follow = today.plusDays(rule.getFollowUpDays());
            }
        }
        lead.setNextFollowUpDate(follow);
        lead.setLastActivityAt(Instant.now());
        lead.setScore(LeadScoreCalculator.compute(lead, kind));
        Lead saved = leadRepository.save(lead);

        LeadActivity activity = new LeadActivity();
        activity.setClientId(saved.getClientId());
        activity.setLeadId(saved.getId());
        activity.setType(type);
        activity.setOutcome(outcome);
        activity.setNote(LeadFactory.cut(note, 500));
        activity.setNextFollowUpDate(follow);
        activityRepository.save(activity);

        if (limitReached && saved.getOwnerUserId() != null) {
            notificationService.notifyUser(saved.getOwnerUserId(), saved.getClientId(),
                    notice("Attempt limit reached", saved.getName() + " did not answer "
                            + saved.getAttempts() + " times. Change the stage or hand it over", saved));
        }
        return detail(saved);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void receiveFromMeta(MetaLeadReceivedEvent event) {
        Long clientId = event.clientId();
        if (event.externalLeadId() != null && leadRepository.existsByClientIdAndExternalLeadId(clientId, event.externalLeadId())) {
            return;
        }
        Map<String, String> fields = LeadFields.normalizeKeys(event.fields());
        String extras = LeadFields.extras(fields);
        String notes = (event.formName() == null ? "" : "Form: " + event.formName())
                + (extras == null ? "" : (event.formName() == null ? "" : ". ") + extras);
        Lead saved = leadFactory.create(new LeadDraft(clientId, event.campaignId(), event.formLinkId(), event.externalLeadId(),
                LeadFields.name(fields), LeadFields.phone(fields), LeadFields.email(fields), LeadFields.city(fields),
                LeadSource.META_FORM, event.ownerUserId(), event.createdAt(), notes, event.test()));
        systemLine(saved, "Lead received from Meta form" + (event.formName() == null ? "" : " " + event.formName()));
        eventPublisher.publishEvent(new LeadReceivedEvent(saved.getId(), clientId, saved.getOwnerUserId(), saved.getName(),
                LeadSource.META_FORM, event.formName(), event.test()));
    }

    // ------------------------------------------------------------------ helpers

    private LeadDetailResponse detail(Lead lead) {
        List<LeadActivity> activities = currentUserService.getRole().isStaff()
                ? activityRepository.findByLeadIdOrderByIdDesc(lead.getId()) : new ArrayList<>();
        return new LeadDetailResponse(leadMapper.toResponse(lead), leadMapper.toActivityResponses(activities));
    }

    private void systemLine(Lead lead, String text) {
        LeadActivity line = new LeadActivity();
        line.setClientId(lead.getClientId());
        line.setLeadId(lead.getId());
        line.setType(ActivityType.SYSTEM);
        line.setNote(LeadFactory.cut(text, 500));
        activityRepository.save(line);
    }

    private void checkContact(String phone, String email) {
        if (phone == null && email == null) {
            throw new ValidationException("Enter a phone number or an email");
        }
        if (email != null && !LeadScoreCalculator.isValidEmail(email)) {
            throw new ValidationException("The email is not valid");
        }
        if (phone != null && !PhoneUtil.isValidMobile(phone)) {
            throw new ValidationException("The phone must be a 10 digit mobile number");
        }
    }

    /** The client's manager, else the signed-in agency user. */
    private Long defaultOwner(Long clientId) {
        Long manager = leadFactory.managerOf(clientId);
        if (manager != null) {
            return manager;
        }
        return currentUserService.getRole().isStaff() ? currentUserService.getUserId() : null;
    }

    private StageKind kindOf(Long stageId) {
        return stageRepository.findById(stageId).map(PipelineStage::getKind).orElse(StageKind.OPEN);
    }

    private Lead findLead(Long id) {
        Lead lead = leadRepository.findById(id).orElseThrow(() -> new NotFoundException("Lead not found"));
        clientAccessService.assertCanAccess(lead.getClientId());
        return lead;
    }

    private NotificationRequest notice(String title, String message, Lead lead) {
        return new NotificationRequest(NotificationType.LEAD, LeadFactory.cut(title, 150), LeadFactory.cut(message, 500),
                lead.getId(), "leads.html?id=" + lead.getId());
    }

    private Sort sortOf(String sort) {
        String key = sort == null ? "new" : sort.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "old" -> Sort.by("id").ascending();
            case "name" -> Sort.by("name").ascending();
            case "score" -> Sort.by("score").descending();
            case "followup" -> Sort.by("nextFollowUpDate").ascending();
            default -> Sort.by("id").descending();
        };
    }

    private static String blankToNull(String value) {
        return LeadFactory.blankToNull(value);
    }
}