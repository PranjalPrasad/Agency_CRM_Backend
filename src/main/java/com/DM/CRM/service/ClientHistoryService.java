package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.ClientHistoryResponse;
import com.DM.CRM.dto.responseDto.PageResponse;

public interface ClientHistoryService {

    /** Call inside the transaction of the change. The signed-in user is the actor. */
    void record(Long clientId, String clientName, String action, String detail);

    /** clientId null = all clients the user may see. */
    PageResponse<ClientHistoryResponse> history(Long clientId, int page, int size);
}