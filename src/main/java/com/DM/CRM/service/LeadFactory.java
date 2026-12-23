package com.DM.CRM.service;

import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.Lead;
import com.DM.CRM.entity.PipelineStage;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.enums.StageKind;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.CampaignRepository;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.repository.PipelineStageRepository;
import com.DM.CRM.repository.UserClientAccessRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.util.LeadScoreCalculator;
import com.DM.CRM.util.PhoneUtil;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * The one place that builds and saves a new lead (Meta webhook, CSV import and manual entry all use it),
 * plus the checks they share: campaign of this client, owner who works on this client.
 * It never checks roles or client access: the calling service does that first.
 */
@Component
public class LeadFactory {

    private final PipelineStageRepository stageRepository;
    private final LeadRepository leadRepository;
    private final CampaignRepository campaignRepository;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final UserClientAccessRepository userClientAccessRepository;

    public LeadFactory(PipelineStageRepository stageRepository,
                       LeadRepository leadRepository,
                       CampaignRepository campaignRepository,
                       ClientRepository clientRepository,
                       UserRepository userRepository,
                       UserClientAccessRepository userClientAccessRepository) {
        this.stageRepository = stageRepository;
        this.leadRepository = leadRepository;
        this.campaignRepository = campaignRepository;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.userClientAccessRepository = userClientAccessRepository;
    }

    /** Saves the lead in the first active OPEN stage, with its first score. */
    public Lead create(LeadDraft draft) {
        PipelineStage stage = firstOpenStage();
        String phone = PhoneUtil.normalize(draft.phone());
        String email = blankToNull(draft.email());
        String name = blankToNull(draft.name());
        if (name == null) {
            name = phone != null ? phone : (email != null ? email : "Unknown");
        }

        Lead lead = new Lead();
        lead.setClientId(draft.clientId());
        lead.setCampaignId(draft.campaignId());
        lead.setFormLinkId(draft.formLinkId());
        lead.setExternalLeadId(draft.externalLeadId());
        lead.setName(cut(name, 150));
        lead.setPhone(phone);
        lead.setEmail(cut(email, 150));
        lead.setCity(cut(blankToNull(draft.city()), 100));
        lead.setSource(draft.source());
        lead.setStageId(stage.getId());
        lead.setOwnerUserId(draft.ownerUserId());
        lead.setAttempts(0);
        lead.setContactCount(0);
        lead.setInterested(false);
        lead.setReceivedAt(draft.receivedAt() == null ? Instant.now() : draft.receivedAt());
        lead.setTest(draft.test());
        lead.setNotes(cut(blankToNull(draft.notes()), 500));
        lead.setScore(LeadScoreCalculator.compute(lead, StageKind.OPEN));
        return leadRepository.save(lead);
    }

    public PipelineStage firstOpenStage() {
        return stageRepository.findFirstByActiveTrueAndKindOrderBySortOrderAsc(StageKind.OPEN)
                .orElseThrow(() -> new ConflictException("The pipeline has no active Open stage. Add one in the pipeline settings"));
    }

    public void checkCampaign(Long clientId, Long campaignId) {
        if (campaignId != null && !campaignRepository.existsByIdAndClientId(campaignId, clientId)) {
            throw new ValidationException("Campaign not found for this client");
        }
    }

    /** The owner must be an active agency user. Except the Owner role, they must be assigned to the client. */
    public User checkOwner(Long clientId, Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ValidationException("Lead owner not found"));
        if (user.getStatus() != EntityStatus.ACTIVE || !user.getRole().isStaff()) {
            throw new ValidationException("The lead owner must be an active agency team member");
        }
        if (user.getRole() != Role.AGENCY_ADMIN) {
            Client client = clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
            boolean works = userClientAccessRepository.existsByUserIdAndClientId(userId, clientId)
                    || userId.equals(client.getManagerUserId());
            if (!works) {
                throw new ValidationException("The lead owner is not assigned to this client");
            }
        }
        return user;
    }

    /** The client's manager, or null when the client has none. */
    public Long managerOf(Long clientId) {
        return clientRepository.findById(clientId).map(Client::getManagerUserId).orElse(null);
    }

    public static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}