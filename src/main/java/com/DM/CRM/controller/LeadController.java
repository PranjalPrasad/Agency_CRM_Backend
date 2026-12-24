package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.LeadStageRequest;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.PipelineStageRepository;
import com.DM.CRM.dto.requestDto.LeadActivityRequest;
import com.DM.CRM.dto.requestDto.LeadOwnerRequest;
import com.DM.CRM.dto.requestDto.LeadRequest;
import com.DM.CRM.dto.requestDto.LeadStatusRequest;
import com.DM.CRM.dto.requestDto.LeadUpdateRequest;
import com.DM.CRM.dto.requestDto.PipelineConfigRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ClientResponse;
import com.DM.CRM.dto.responseDto.LeadDetailResponse;
import com.DM.CRM.dto.responseDto.LeadExportResponse;
import com.DM.CRM.dto.responseDto.LeadImportResponse;
import com.DM.CRM.dto.responseDto.LeadResponse;
import com.DM.CRM.dto.responseDto.LeadStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.PipelineConfigResponse;
import com.DM.CRM.enums.LeadSource;
import com.DM.CRM.service.LeadExportService;
import com.DM.CRM.service.LeadImportService;
import com.DM.CRM.service.LeadService;
import com.DM.CRM.service.PipelineConfigService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * Step 13 endpoints: leads, timeline, pipeline settings, CSV import and export.
 * Controller only validates and calls one service method. All rules live in the services.
 * Fixed paths (stats, export, import, pipeline-config) are matched before /{id}.
 */
@RestController
@RequestMapping("/api/leads")
public class LeadController {

    private final LeadService leadService;
    private final PipelineConfigService pipelineConfigService;
    private final LeadImportService importService;
    private final LeadExportService exportService;

    private final PipelineStageRepository stageRepository;

    public LeadController(PipelineStageRepository stageRepository,
                          LeadService leadService,
                          PipelineConfigService pipelineConfigService,
                          LeadImportService importService,
                          LeadExportService exportService) {
        this.stageRepository = stageRepository;
        this.leadService = leadService;
        this.pipelineConfigService = pipelineConfigService;
        this.importService = importService;
        this.exportService = exportService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<LeadResponse>> list(@RequestParam(required = false) Long clientId,
                                                        @RequestParam(required = false) Long campaignId,
                                                        @RequestParam(required = false) Long stageId,
                                                        @RequestParam(required = false) Long ownerUserId,
                                                        @RequestParam(required = false) LeadSource source,
                                                        @RequestParam(defaultValue = "false") boolean dueOnly,
                                                        @RequestParam(required = false) String q,
                                                        @RequestParam(defaultValue = "new") String sort,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(leadService.list(clientId, campaignId, stageId, ownerUserId, source, dueOnly, q,
                sort, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeadStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(leadService.stats(clientId));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) Long clientId,
                                         @RequestParam(required = false) Long campaignId,
                                         @RequestParam(required = false) Long stageId,
                                         @RequestParam(required = false) Long ownerUserId,
                                         @RequestParam(required = false) LeadSource source,
                                         @RequestParam(defaultValue = "false") boolean dueOnly,
                                         @RequestParam(required = false) String q) {
        LeadExportResponse file = exportService.export(clientId, campaignId, stageId, ownerUserId, source, dueOnly, q);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header("Content-Disposition", disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.data());
    }

    @PostMapping(value = "/import", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadImportResponse> importCsv(@RequestParam Long clientId,
                                                     @RequestParam(required = false) Long campaignId,
                                                     @RequestParam(required = false) Long ownerUserId,
                                                     @RequestParam("file") MultipartFile file) {
        return ApiResponse.success(importService.importCsv(clientId, campaignId, ownerUserId, file), "Import finished");
    }

    @GetMapping("/pipeline-config")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PipelineConfigResponse> pipelineConfig() {
        return ApiResponse.success(pipelineConfigService.get());
    }

    @PutMapping("/pipeline-config")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<PipelineConfigResponse> updatePipelineConfig(@Valid @RequestBody PipelineConfigRequest request) {
        return ApiResponse.success(pipelineConfigService.update(request), "Pipeline settings saved");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadResponse> create(@Valid @RequestBody LeadRequest request) {
        return ApiResponse.success(leadService.create(request), "Lead added");
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<LeadDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(leadService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadResponse> update(@PathVariable Long id, @Valid @RequestBody LeadUpdateRequest request) {
        return ApiResponse.success(leadService.update(id, request), "Lead updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadResponse> changeStage(@PathVariable Long id, @Valid @RequestBody LeadStatusRequest request) {
        return ApiResponse.success(leadService.changeStage(id, request), "Stage changed");
    }

    @PatchMapping("/{id}/stage")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadResponse> changeStageByName(@PathVariable Long id,
                                                       @Valid @RequestBody LeadStageRequest request) {
        Long stageId = stageRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(s -> s.getName().equalsIgnoreCase(request.stage().trim()))
                .findFirst()
                .orElseThrow(() -> new ValidationException("Stage not found"))
                .getId();
        return ApiResponse.success(leadService.changeStage(id, new LeadStatusRequest(stageId, request.lostReason())),
                "Stage changed");
    }

    @PatchMapping("/{id}/owner")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadResponse> changeOwner(@PathVariable Long id, @Valid @RequestBody LeadOwnerRequest request) {
        return ApiResponse.success(leadService.changeOwner(id, request), "Owner changed");
    }

    @PostMapping("/{id}/activities")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<LeadDetailResponse> addActivity(@PathVariable Long id, @Valid @RequestBody LeadActivityRequest request) {
        return ApiResponse.success(leadService.addActivity(id, request), "Activity saved");
    }
}