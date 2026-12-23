package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ClientPlanRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ClientPlanOverviewResponse;
import com.DM.CRM.service.ClientPlanService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Step 14 endpoints: the plan of one client. Controller only validates and calls one service method. */
@RestController
@RequestMapping("/api/clients/{clientId}/plan")
public class ClientPlanController {

    private final ClientPlanService clientPlanService;

    public ClientPlanController(ClientPlanService clientPlanService) {
        this.clientPlanService = clientPlanService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT')")
    public ApiResponse<ClientPlanOverviewResponse> get(@PathVariable Long clientId) {
        return ApiResponse.success(clientPlanService.get(clientId));
    }

    @PutMapping
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ClientPlanOverviewResponse> assign(@PathVariable Long clientId,
                                                          @Valid @RequestBody ClientPlanRequest request) {
        return ApiResponse.success(clientPlanService.assign(clientId, request), "Plan saved");
    }
}