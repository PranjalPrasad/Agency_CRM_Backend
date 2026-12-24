package com.DM.CRM.service;

import com.DM.CRM.dto.requestDto.ClientNoteRequest;
import com.DM.CRM.dto.responseDto.ClientSideResponse;
import com.DM.CRM.dto.responseDto.ClientSummaryResponse;
import com.DM.CRM.dto.responseDto.ClientTimelineResponse;
import com.DM.CRM.dto.responseDto.PageResponse;

import java.util.List;

public interface ClientProfileService {

    ClientSummaryResponse summary();

    ClientSideResponse side(Long clientId);

    PageResponse<ClientTimelineResponse> timeline(Long clientId, String q, int page, int size);

    void addNote(Long clientId, ClientNoteRequest request);

    /** Soft delete. Returns how many clients were archived. */
    int archive(List<Long> ids);
}