package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ActivityRuleRequest;
import com.DM.CRM.dto.requestDto.PipelineConfigRequest;
import com.DM.CRM.dto.requestDto.PipelineStageRequest;
import com.DM.CRM.dto.responseDto.ActivityRuleResponse;
import com.DM.CRM.dto.responseDto.PipelineConfigResponse;
import com.DM.CRM.dto.responseDto.PipelineStageResponse;
import com.DM.CRM.entity.ActivityRule;
import com.DM.CRM.entity.PipelineStage;
import com.DM.CRM.enums.ActivityType;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.StageKind;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.ActivityRuleRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.repository.PipelineStageRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.PipelineConfigService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Step 13: pipeline stages and follow-up rules (agency wide). Owner and Manager can change them.
 * Safety rules: the first stage is an active Open stage (new leads land there), there is at least one active
 * Won and one active Lost stage, names are unique, and a stage that still has leads cannot be removed.
 */
@Service
@Transactional
public class PipelineConfigServiceImpl implements PipelineConfigService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final List<ActivityType> RULE_TYPES =
            List.of(ActivityType.CALL, ActivityType.WHATSAPP, ActivityType.EMAIL, ActivityType.MEETING);

    private final PipelineStageRepository stageRepository;
    private final ActivityRuleRepository ruleRepository;
    private final LeadRepository leadRepository;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public PipelineConfigServiceImpl(PipelineStageRepository stageRepository,
                                     ActivityRuleRepository ruleRepository,
                                     LeadRepository leadRepository,
                                     CurrentUserService currentUserService,
                                     AuditService auditService) {
        this.stageRepository = stageRepository;
        this.ruleRepository = ruleRepository;
        this.leadRepository = leadRepository;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public PipelineConfigResponse get() {
        List<PipelineStageResponse> stages = new ArrayList<>();
        for (PipelineStage stage : stageRepository.findAllByOrderBySortOrderAsc()) {
            stages.add(new PipelineStageResponse(stage.getId(), stage.getName(), stage.getSortOrder(), stage.getKind(),
                    stage.getKind().getLabel(), stage.isActive()));
        }
        List<ActivityRuleResponse> rules = new ArrayList<>();
        for (ActivityRule rule : ruleRepository.findAllByOrderByIdAsc()) {
            rules.add(new ActivityRuleResponse(rule.getActivityType(), rule.getActivityType().getLabel(),
                    rule.getFollowUpDays(), rule.getMaxAttempts()));
        }
        return new PipelineConfigResponse(stages, rules);
    }

    @Override
    public PipelineConfigResponse update(PipelineConfigRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        validateStages(request.stages());
        Map<Long, PipelineStage> existing = new HashMap<>();
        for (PipelineStage stage : stageRepository.findAll()) {
            existing.put(stage.getId(), stage);
        }
        Set<Long> keep = new HashSet<>();
        for (PipelineStageRequest item : request.stages()) {
            if (item.id() != null) {
                if (!existing.containsKey(item.id())) {
                    throw new ValidationException("Stage " + item.id() + " was not found");
                }
                if (!keep.add(item.id())) {
                    throw new ValidationException("A stage is listed twice");
                }
            }
        }
        // remove first, so a new stage can reuse the name of a removed one
        for (PipelineStage stage : existing.values()) {
            if (!keep.contains(stage.getId())) {
                long leads = leadRepository.countByStageId(stage.getId());
                if (leads > 0) {
                    throw new ConflictException("The stage " + stage.getName() + " still has " + leads
                            + " leads. Move them first, or keep the stage and make it inactive");
                }
                stageRepository.delete(stage);
            }
        }
        stageRepository.flush();

        int position = 1;
        for (PipelineStageRequest item : request.stages()) {
            PipelineStage stage = item.id() == null ? new PipelineStage() : existing.get(item.id());
            stage.setName(item.name().trim());
            stage.setKind(item.kind());
            stage.setActive(item.active());
            stage.setSortOrder(position++);
            stageRepository.save(stage);
        }
        if (request.rules() != null) {
            saveRules(request.rules());
        }
        auditService.record(AuditCategory.SETTINGS, null, null, "Lead pipeline settings changed: "
                + request.stages().size() + " stages");
        return get();
    }

    private void validateStages(List<PipelineStageRequest> stages) {
        Set<String> names = new HashSet<>();
        boolean activeWon = false;
        boolean activeLost = false;
        for (PipelineStageRequest stage : stages) {
            if (!names.add(stage.name().trim().toLowerCase(Locale.ROOT))) {
                throw new ValidationException("Two stages have the name " + stage.name().trim());
            }
            if (stage.active() && stage.kind() == StageKind.WON) {
                activeWon = true;
            }
            if (stage.active() && stage.kind() == StageKind.LOST) {
                activeLost = true;
            }
        }
        PipelineStageRequest first = stages.get(0);
        if (first.kind() != StageKind.OPEN || !first.active()) {
            throw new ValidationException("The first stage must be an active Open stage, because new leads land there");
        }
        if (!activeWon || !activeLost) {
            throw new ValidationException("Keep at least one active Won stage and one active Lost stage");
        }
    }

    private void saveRules(List<ActivityRuleRequest> rules) {
        Set<ActivityType> seen = new HashSet<>();
        for (ActivityRuleRequest item : rules) {
            if (!RULE_TYPES.contains(item.activityType())) {
                throw new ValidationException("Rules exist only for Call, WhatsApp, Email and Meeting");
            }
            if (!seen.add(item.activityType())) {
                throw new ValidationException("The rule for " + item.activityType().getLabel() + " is listed twice");
            }
            ActivityRule rule = ruleRepository.findByActivityType(item.activityType()).orElseGet(ActivityRule::new);
            rule.setActivityType(item.activityType());
            rule.setFollowUpDays(item.followUpDays());
            rule.setMaxAttempts(item.maxAttempts());
            ruleRepository.save(rule);
        }
    }
}