package com.DM.CRM.service;

import com.DM.CRM.dto.requestDto.LeadActivityRequest;
import com.DM.CRM.dto.requestDto.LeadOwnerRequest;
import com.DM.CRM.dto.requestDto.LeadRequest;
import com.DM.CRM.dto.requestDto.LeadStatusRequest;
import com.DM.CRM.dto.requestDto.LeadUpdateRequest;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.LeadDetailResponse;
import com.DM.CRM.dto.responseDto.LeadResponse;
import com.DM.CRM.dto.responseDto.LeadStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.LeadSource;
import com.DM.CRM.event.MetaLeadReceivedEvent;

/**
 * Step 13: leads, pipeline stage changes and the activity timeline with automatic follow-ups.
 */
public interface LeadService {

    /** dueOnly = true shows only open leads whose follow-up date is today or earlier. */
    PageResponse<LeadResponse> list(Long clientId, Long campaignId, Long stageId, Long ownerUserId, LeadSource source,
                                    boolean dueOnly, String q, String sort, int page, int size);

    LeadStatsResponse stats(Long clientId);

    LeadDetailResponse get(Long id);

    LeadResponse create(LeadRequest request);

    LeadResponse update(Long id, LeadUpdateRequest request);

    /** Moves the lead to another stage. A Lost stage needs a reason. */
    LeadResponse changeStage(Long id, LeadStatusRequest request);

    /** Makes a new client from this lead and hides the lead from the Leads screen. Owner only. */
    ClientResponse convertToClient(Long id);

    LeadResponse changeOwner(Long id, LeadOwnerRequest request);

    /** Logs a call, message, meeting or note. Counts attempts, sets the next follow-up and updates the score. */
    LeadDetailResponse addActivity(Long id, LeadActivityRequest request);

    /**
     * For the Meta lead-form webhook (nobody is signed in). Saves the lead, skips one that was already saved
     * (same Meta lead id) and publishes LeadReceivedEvent. Runs in its own transaction, so a failed lead
     * never breaks the webhook call.
     */
    void receiveFromMeta(MetaLeadReceivedEvent event);
}