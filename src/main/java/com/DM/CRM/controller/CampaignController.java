package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.CampaignCreativesRequest;
import com.DM.CRM.dto.requestDto.CampaignDecisionRequest;
import com.DM.CRM.dto.requestDto.CampaignMetricRequest;
import com.DM.CRM.dto.requestDto.CampaignRequest;
import com.DM.CRM.dto.requestDto.CampaignUpdateRequest;
import com.DM.CRM.dto.responseDto.*;
import com.DM.CRM.enums.CampaignStatus;
import com.DM.CRM.enums.Platform;
import com.DM.CRM.service.CampaignMetricService;
import com.DM.CRM.service.CampaignPublishService;
import com.DM.CRM.service.CampaignService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Step 12 endpoints: campaigns, approval, going live, daily numbers.
 * Controller only validates and calls one service method. All rules live in the services.
 */
@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {

    private final CampaignService campaignService;
    private final CampaignPublishService publishService;
    private final CampaignMetricService metricService;

    public CampaignController(CampaignService campaignService,
                              CampaignPublishService publishService,
                              CampaignMetricService metricService) {
        this.campaignService = campaignService;
        this.publishService = publishService;
        this.metricService = metricService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<CampaignResponse>> list(@RequestParam(required = false) Long clientId,
                                                            @RequestParam(required = false) CampaignStatus status,
                                                            @RequestParam(required = false) Platform platform,
                                                            @RequestParam(required = false) String q,
                                                            @RequestParam(defaultValue = "new") String sort,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(campaignService.list(clientId, status, platform, q, sort, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CampaignStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(campaignService.stats(clientId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> create(@Valid @RequestBody CampaignRequest request) {
        return ApiResponse.success(campaignService.create(request), "Campaign created");
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CampaignDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(campaignService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> update(@PathVariable Long id, @Valid @RequestBody CampaignUpdateRequest request) {
        return ApiResponse.success(campaignService.update(id, request), "Campaign updated");
    }

    @PutMapping("/{id}/creatives")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignDetailResponse> setCreatives(@PathVariable Long id,
                                                            @Valid @RequestBody CampaignCreativesRequest request) {
        return ApiResponse.success(campaignService.setCreatives(id, request), "Creatives updated");
    }

    // ---------------------------------------------------------- approval and schedule

    @PostMapping("/{id}/submit-approval")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> submitForApproval(@PathVariable Long id) {
        return ApiResponse.success(campaignService.submitForApproval(id), "Sent for approval");
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CampaignResponse> approve(@PathVariable Long id,
                                                 @Valid @RequestBody(required = false) CampaignDecisionRequest request) {
        return ApiResponse.success(campaignService.approve(id, request), "Campaign approved");
    }

    @PostMapping("/{id}/request-changes")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CampaignResponse> requestChanges(@PathVariable Long id,
                                                        @Valid @RequestBody CampaignDecisionRequest request) {
        return ApiResponse.success(campaignService.requestChanges(id, request), "Changes requested");
    }

    @PostMapping("/{id}/schedule")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> schedule(@PathVariable Long id) {
        return ApiResponse.success(campaignService.schedule(id), "Campaign scheduled");
    }

    // ---------------------------------------------------------- going live

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> publish(@PathVariable Long id) {
        return ApiResponse.success(publishService.publish(id), "Campaign is live");
    }

    @PostMapping("/{id}/pause")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> pause(@PathVariable Long id) {
        return ApiResponse.success(publishService.pause(id), "Campaign paused");
    }

    @PostMapping("/{id}/resume")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> resume(@PathVariable Long id) {
        return ApiResponse.success(publishService.resume(id), "Campaign resumed");
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignResponse> complete(@PathVariable Long id) {
        return ApiResponse.success(publishService.complete(id), "Campaign completed");
    }

    // ---------------------------------------------------------- daily numbers

    @GetMapping("/{id}/metrics")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CampaignMetricsResponse> metrics(@PathVariable Long id,
                                                        @RequestParam(required = false)
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                        @RequestParam(required = false)
                                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success(metricService.get(id, from, to));
    }

    @PostMapping("/{id}/metrics")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<CampaignMetricResponse> saveMetric(@PathVariable Long id,
                                                          @Valid @RequestBody CampaignMetricRequest request) {
        return ApiResponse.success(metricService.save(id, request), "Numbers saved");
    }
}