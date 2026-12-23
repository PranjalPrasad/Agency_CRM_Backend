package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.MetaFormLinkPatchRequest;
import com.DM.CRM.dto.requestDto.MetaFormLinkRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.IntegrationLogResponse;
import com.DM.CRM.dto.responseDto.MetaConnectionResponse;
import com.DM.CRM.dto.responseDto.MetaFormLinkResponse;
import com.DM.CRM.dto.responseDto.MetaFormLinkStatusResponse;
import com.DM.CRM.dto.responseDto.MetaFormResponse;
import com.DM.CRM.dto.responseDto.MetaStatsResponse;
import com.DM.CRM.dto.responseDto.OAuthStartResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.service.MetaIntegrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Step 11 endpoints: Meta connections, lead-form links, log and stats. Routes are exactly the ones meta-api.js calls.
 * Owner, Manager and Ads manager only. The OAuth callback is public (SecurityConfig), so it has no @PreAuthorize:
 * the one-time state value proves who started the login.
 */
@RestController
@RequestMapping("/api/integrations/meta")
public class MetaIntegrationController {

    private static final String ROLES = "hasAnyRole('AGENCY_ADMIN','EXECUTIVE')";

    private final MetaIntegrationService metaIntegrationService;

    public MetaIntegrationController(MetaIntegrationService metaIntegrationService) {
        this.metaIntegrationService = metaIntegrationService;
    }

    @GetMapping("/connections")
    @PreAuthorize(ROLES)
    public ApiResponse<List<MetaConnectionResponse>> connections(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(metaIntegrationService.connections(clientId));
    }

    @GetMapping("/oauth/start")
    @PreAuthorize(ROLES)
    public ApiResponse<OAuthStartResponse> start(@RequestParam("client") Long clientId) {
        return ApiResponse.success(metaIntegrationService.startConnect(clientId));
    }

    /** Browser lands here after Meta login. Sends it on to the frontend with ?meta=connected, denied or error. */
    @GetMapping("/oauth/callback")
    public ResponseEntity<Void> callback(@RequestParam(required = false) String code,
                                         @RequestParam(required = false) String state,
                                         @RequestParam(required = false) String error) {
        String target = metaIntegrationService.completeConnect(code, state, error);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }

    @DeleteMapping("/connections/{id}")
    @PreAuthorize(ROLES)
    public ApiResponse<Void> disconnect(@PathVariable Long id) {
        metaIntegrationService.disconnect(id);
        return ApiResponse.success(null, "Disconnected");
    }

    @GetMapping("/connections/{id}/forms")
    @PreAuthorize(ROLES)
    public ApiResponse<List<MetaFormResponse>> forms(@PathVariable Long id) {
        return ApiResponse.success(metaIntegrationService.forms(id));
    }

    @GetMapping("/form-links")
    @PreAuthorize(ROLES)
    public ApiResponse<List<MetaFormLinkResponse>> formLinks(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(metaIntegrationService.formLinks(clientId));
    }

    @PostMapping("/form-links")
    @PreAuthorize(ROLES)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MetaFormLinkResponse> linkForm(@Valid @RequestBody MetaFormLinkRequest request) {
        return ApiResponse.success(metaIntegrationService.linkForm(request), "Form linked");
    }

    @PatchMapping("/form-links/{id}")
    @PreAuthorize(ROLES)
    public ApiResponse<MetaFormLinkResponse> updateFormLink(@PathVariable Long id, @Valid @RequestBody MetaFormLinkPatchRequest request) {
        return ApiResponse.success(metaIntegrationService.updateFormLink(id, request), "Form link updated");
    }

    @DeleteMapping("/form-links/{id}")
    @PreAuthorize(ROLES)
    public ApiResponse<Void> unlinkForm(@PathVariable Long id) {
        metaIntegrationService.unlinkForm(id);
        return ApiResponse.success(null, "Form unlinked");
    }

    @GetMapping("/form-links/{id}/status")
    @PreAuthorize(ROLES)
    public ApiResponse<MetaFormLinkStatusResponse> formLinkStatus(@PathVariable Long id) {
        return ApiResponse.success(metaIntegrationService.formLinkStatus(id));
    }

    @PostMapping("/form-links/{id}/test-lead")
    @PreAuthorize(ROLES)
    public ApiResponse<MetaFormLinkResponse> sendTestLead(@PathVariable Long id) {
        return ApiResponse.success(metaIntegrationService.sendTestLead(id), "Test lead sent");
    }

    @GetMapping("/log")
    @PreAuthorize(ROLES)
    public ApiResponse<PageResponse<IntegrationLogResponse>> log(@RequestParam(required = false) Long clientId,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(metaIntegrationService.log(clientId, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize(ROLES)
    public ApiResponse<MetaStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(metaIntegrationService.stats(clientId));
    }
}