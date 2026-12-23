package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.AiAskRequest;
import com.DM.CRM.dto.responseDto.AiAnswerResponse;
import com.DM.CRM.dto.responseDto.AiStatusResponse;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.service.AiService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 18 endpoints: AI assistant. Controller only validates and calls one service method.
 * Later: POST /ai/leads/ask (same shape, reads the Leads numbers).
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/campaigns/ask")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<AiAnswerResponse> askAboutCampaigns(@Valid @RequestBody AiAskRequest request) {
        return ApiResponse.success(aiService.askAboutCampaigns(request));
    }

    @GetMapping("/status")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<AiStatusResponse> status() {
        return ApiResponse.success(aiService.status());
    }
}