package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.AdAccountResponse;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.OAuthStartResponse;
import com.DM.CRM.dto.responseDto.ServiceStatusResponse;
import com.DM.CRM.dto.responseDto.ServiceTestResponse;
import com.DM.CRM.service.IntegrationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Step 11 endpoints: Services list, Test button and Google login.
 * The Google callback is public (SecurityConfig), so it has no @PreAuthorize.
 */
@RestController
@RequestMapping("/api/integrations")
public class IntegrationController {

    private final IntegrationService integrationService;

    public IntegrationController(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @GetMapping("/services")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<List<ServiceStatusResponse>> services() {
        return ApiResponse.success(integrationService.services());
    }

    @PostMapping("/{key}/test")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ServiceTestResponse> test(@PathVariable String key) {
        return ApiResponse.success(integrationService.test(key));
    }

    @GetMapping("/google/oauth/start")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<OAuthStartResponse> startGoogle(@RequestParam("client") Long clientId) {
        return ApiResponse.success(integrationService.startGoogle(clientId));
    }

    @GetMapping("/google/oauth/callback")
    public ResponseEntity<Void> googleCallback(@RequestParam(required = false) String code,
                                               @RequestParam(required = false) String state,
                                               @RequestParam(required = false) String error) {
        String target = integrationService.completeGoogle(code, state, error);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }

    @GetMapping("/google/accounts")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<List<AdAccountResponse>> googleAccounts(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(integrationService.googleAccounts(clientId));
    }
}