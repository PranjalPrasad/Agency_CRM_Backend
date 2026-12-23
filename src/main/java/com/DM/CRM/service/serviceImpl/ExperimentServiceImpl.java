package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ExperimentRequest;
import com.DM.CRM.dto.requestDto.ExperimentStatsRequest;
import com.DM.CRM.dto.requestDto.ExperimentVariantRequest;
import com.DM.CRM.dto.requestDto.ExperimentVariantStatsRequest;
import com.DM.CRM.dto.requestDto.ExperimentWinnerRequest;
import com.DM.CRM.dto.requestDto.LearningRequest;
import com.DM.CRM.dto.responseDto.ExperimentResponse;
import com.DM.CRM.dto.responseDto.LearningResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.Experiment;
import com.DM.CRM.entity.ExperimentVariant;
import com.DM.CRM.entity.Learning;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.ExperimentStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ExperimentMapper;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.CreativeRepository;
import com.DM.CRM.repository.ExperimentRepository;
import com.DM.CRM.repository.ExperimentVariantRepository;
import com.DM.CRM.repository.LearningRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ExperimentService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.MetricsMath;
import com.DM.CRM.util.MoneyUtil;
import com.DM.CRM.util.WinnerSuggester;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Step 12: A/B experiments and learnings. Agency staff only (client users get 403).
 * An experiment compares 2 to 4 variants. The system only SUGGESTS a winner (WinnerSuggester); a person confirms it.
 * Declaring a winner completes the experiment, saves a learning for the client and writes the audit log.
 */
@Service
@Transactional
public class ExperimentServiceImpl implements ExperimentService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final Role[] CAN_READ = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.DESIGNER};

    private final ExperimentRepository experimentRepository;
    private final ExperimentVariantRepository variantRepository;
    private final LearningRepository learningRepository;
    private final CampaignRepository campaignRepository;
    private final CreativeRepository creativeRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ExperimentMapper experimentMapper;
    private final AuditService auditService;

    public ExperimentServiceImpl(ExperimentRepository experimentRepository,
                                 ExperimentVariantRepository variantRepository,
                                 LearningRepository learningRepository,
                                 CampaignRepository campaignRepository,
                                 CreativeRepository creativeRepository,
                                 ClientRepository clientRepository,
                                 CurrentUserService currentUserService,
                                 ClientAccessService clientAccessService,
                                 ExperimentMapper experimentMapper,
                                 AuditService auditService) {
        this.experimentRepository = experimentRepository;
        this.variantRepository = variantRepository;
        this.learningRepository = learningRepository;
        this.campaignRepository = campaignRepository;
        this.creativeRepository = creativeRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.experimentMapper = experimentMapper;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------ experiments

    @Override
    @Transactional(readOnly = true)
    public List<ExperimentResponse> list(Long campaignId) {
        currentUserService.assertAnyRole(CAN_READ);

        findCampaign(campaignId);
        return experimentMapper.toResponses(experimentRepository.findByCampaignIdOrderByIdDesc(campaignId));
    }

    @Override
    public ExperimentResponse create(Long campaignId, ExperimentRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Campaign campaign = findCampaign(campaignId);
        if (campaign.getStatus() == CampaignStatus.COMPLETED) {
            throw new ConflictException("A completed campaign cannot get a new experiment");
        }
        Set<String> labels = new HashSet<>();
        Set<Long> creativeIds = new LinkedHashSet<>();
        for (ExperimentVariantRequest variant : request.variants()) {
            if (!labels.add(variant.label().trim().toLowerCase(Locale.ROOT))) {
                throw new ValidationException("Every variant needs its own label");
            }
            if (variant.creativeId() != null) {
                creativeIds.add(variant.creativeId());
            }
        }
        if (!creativeIds.isEmpty()
                && creativeRepository.findByClientIdAndIdIn(campaign.getClientId(), creativeIds).size() != creativeIds.size()) {
            throw new ValidationException("A creative was not found for this client");
        }

        Experiment experiment = new Experiment();
        experiment.setClientId(campaign.getClientId());
        experiment.setCampaignId(campaignId);
        experiment.setName(request.name().trim());
        experiment.setHypothesis(blankToNull(request.hypothesis()));
        experiment.setVariableName(blankToNull(request.variable()));
        experiment.setStatus(ExperimentStatus.RUNNING);
        experiment.setStartedOn(DateTimeUtil.today());
        Experiment saved = experimentRepository.save(experiment);

        for (ExperimentVariantRequest item : request.variants()) {
            ExperimentVariant variant = new ExperimentVariant();
            variant.setClientId(campaign.getClientId());
            variant.setExperimentId(saved.getId());
            variant.setLabel(item.label().trim());
            variant.setCreativeId(item.creativeId());
            variant.setSpend(MoneyUtil.ZERO);
            variantRepository.save(variant);
        }
        auditService.record(AuditCategory.CAMPAIGN_EDIT, campaign.getClientId(), saved.getId(),
                "Started experiment " + saved.getName() + " on campaign " + campaign.getName()
                        + " with " + request.variants().size() + " variants");
        return experimentMapper.toResponse(saved);
    }

    @Override
    public ExperimentResponse updateStats(Long id, ExperimentStatsRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Experiment experiment = findExperiment(id);
        if (experiment.getStatus() != ExperimentStatus.RUNNING) {
            throw new ConflictException("The numbers of a completed experiment cannot change");
        }
        Map<Long, ExperimentVariant> variants = new HashMap<>();
        for (ExperimentVariant variant : variantRepository.findByExperimentIdOrderByIdAsc(id)) {
            variants.put(variant.getId(), variant);
        }
        Set<Long> seen = new HashSet<>();
        List<ExperimentVariant> changed = new ArrayList<>();
        for (ExperimentVariantStatsRequest stats : request.variants()) {
            ExperimentVariant variant = variants.get(stats.variantId());
            if (variant == null) {
                throw new ValidationException("Variant " + stats.variantId() + " is not part of this experiment");
            }
            if (!seen.add(stats.variantId())) {
                throw new ValidationException("Variant " + stats.variantId() + " is listed twice");
            }
            if (stats.clicks() > stats.impressions()) {
                throw new ValidationException("Clicks cannot be more than impressions (" + variant.getLabel() + ")");
            }
            variant.setSpend(MoneyUtil.round(stats.spend()));
            variant.setImpressions(stats.impressions());
            variant.setClicks(stats.clicks());
            variant.setLeads(stats.leads());
            variant.setConversions(stats.conversions());
            changed.add(variant);
        }
        variantRepository.saveAll(changed);
        return experimentMapper.toResponse(experiment);
    }

    @Override
    public ExperimentResponse declareWinner(Long id, ExperimentWinnerRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);

        Experiment experiment = findExperiment(id);
        if (experiment.getStatus() != ExperimentStatus.RUNNING) {
            throw new ConflictException("This experiment is already completed");
        }
        List<ExperimentVariant> variants = variantRepository.findByExperimentIdOrderByIdAsc(id);
        Long winnerId = request == null ? null : request.variantId();
        if (winnerId == null) {
            winnerId = WinnerSuggester.suggest(variants).orElseThrow(() -> new ConflictException(
                    "There is too little data, or a tie, to suggest a winner. Choose the winner yourself or add the latest numbers"));
        }
        ExperimentVariant winner = null;
        for (ExperimentVariant variant : variants) {
            if (variant.getId().equals(winnerId)) {
                winner = variant;
            }
        }
        if (winner == null) {
            throw new ValidationException("The winner must be a variant of this experiment");
        }
        experiment.setStatus(ExperimentStatus.COMPLETED);
        experiment.setWinnerVariantId(winner.getId());
        experiment.setEndedOn(DateTimeUtil.today());
        Experiment saved = experimentRepository.save(experiment);

        String note = request == null ? null : blankToNull(request.note());
        String text = "Experiment " + saved.getName() + ": " + winner.getLabel() + " won. " + describe(winner)
                + (note == null ? "" : " " + note);
        Learning learning = new Learning();
        learning.setClientId(saved.getClientId());
        learning.setCampaignId(saved.getCampaignId());
        learning.setExperimentId(saved.getId());
        learning.setText(cut(text, 1000));
        learningRepository.save(learning);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, saved.getClientId(), saved.getId(),
                "Experiment " + saved.getName() + " completed. Winner: " + winner.getLabel());
        return experimentMapper.toResponse(saved);
    }

    // ------------------------------------------------------------------ learnings

    @Override
    @Transactional(readOnly = true)
    public PageResponse<LearningResponse> listLearnings(Long clientId, int page, int size) {
        currentUserService.assertAnyRole(CAN_READ);
        clientAccessService.assertCanAccess(clientId);

        Page<Learning> result = learningRepository.findByClientIdOrderByIdDesc(clientId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return PageResponse.of(experimentMapper.toLearningResponses(result.getContent()), result);
    }

    @Override
    public LearningResponse addLearning(Long clientId, LearningRequest request) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        if (request.campaignId() != null && !campaignRepository.existsByIdAndClientId(request.campaignId(), clientId)) {
            throw new ValidationException("The campaign was not found for this client");
        }
        Learning learning = new Learning();
        learning.setClientId(clientId);
        learning.setCampaignId(request.campaignId());
        learning.setText(request.text().trim());
        Learning saved = learningRepository.save(learning);

        auditService.record(AuditCategory.CAMPAIGN_EDIT, clientId, saved.getId(), "Added a learning");
        return experimentMapper.toLearningResponse(saved);
    }

    // ------------------------------------------------------------------ helpers

    /** Short sentence about the winner: cost per lead when it has leads, else click rate. */
    private String describe(ExperimentVariant variant) {
        if (variant.getLeads() > 0) {
            return "Cost per lead " + MetricsMath.costPerLead(variant.getSpend(), variant.getLeads())
                    + " from " + variant.getLeads() + " leads.";
        }
        return "Click rate " + MetricsMath.ctr(variant.getClicks(), variant.getImpressions()) + "%.";
    }

    private Campaign findCampaign(Long id) {
        Campaign campaign = campaignRepository.findById(id).orElseThrow(() -> new NotFoundException("Campaign not found"));
        clientAccessService.assertCanAccess(campaign.getClientId());
        return campaign;
    }

    private Experiment findExperiment(Long id) {
        Experiment experiment = experimentRepository.findById(id).orElseThrow(() -> new NotFoundException("Experiment not found"));
        clientAccessService.assertCanAccess(experiment.getClientId());
        return experiment;
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max - 3) + "...";
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}