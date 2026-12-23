package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ExperimentRequest;
import com.DM.CRM.dto.requestDto.ExperimentStatsRequest;
import com.DM.CRM.dto.requestDto.ExperimentWinnerRequest;
import com.DM.CRM.dto.requestDto.LearningRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ExperimentResponse;
import com.DM.CRM.dto.responseDto.LearningResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.service.ExperimentService;
import jakarta.validation.Valid;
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

import java.util.List;

/**
 * Step 12 endpoints: A/B experiments and client learnings. Agency staff only.
 * Paths are written in full because they sit under different parents (/campaigns, /experiments, /clients).
 */
@RestController
@RequestMapping("/api")
public class ExperimentController {

    private final ExperimentService experimentService;

    public ExperimentController(ExperimentService experimentService) {
        this.experimentService = experimentService;
    }

    @GetMapping("/campaigns/{campaignId}/experiments")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<List<ExperimentResponse>> list(@PathVariable Long campaignId) {
        return ApiResponse.success(experimentService.list(campaignId));
    }

    @PostMapping("/campaigns/{campaignId}/experiments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ExperimentResponse> create(@PathVariable Long campaignId, @Valid @RequestBody ExperimentRequest request) {
        return ApiResponse.success(experimentService.create(campaignId, request), "Experiment started");
    }

    @PutMapping("/experiments/{id}/stats")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ExperimentResponse> updateStats(@PathVariable Long id, @Valid @RequestBody ExperimentStatsRequest request) {
        return ApiResponse.success(experimentService.updateStats(id, request), "Numbers saved");
    }

    @PostMapping("/experiments/{id}/winner")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ExperimentResponse> declareWinner(@PathVariable Long id,
                                                         @Valid @RequestBody(required = false) ExperimentWinnerRequest request) {
        return ApiResponse.success(experimentService.declareWinner(id, request), "Winner saved");
    }

    @GetMapping("/clients/{clientId}/learnings")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<PageResponse<LearningResponse>> learnings(@PathVariable Long clientId,
                                                                 @RequestParam(defaultValue = "0") int page,
                                                                 @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(experimentService.listLearnings(clientId, page, size));
    }

    @PostMapping("/clients/{clientId}/learnings")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LearningResponse> addLearning(@PathVariable Long clientId, @Valid @RequestBody LearningRequest request) {
        return ApiResponse.success(experimentService.addLearning(clientId, request), "Learning saved");
    }
}