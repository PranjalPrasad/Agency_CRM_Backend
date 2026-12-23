package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ReportScheduleRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ExportJobResponse;
import com.DM.CRM.dto.responseDto.ReportFileResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportScheduleResponse;
import com.DM.CRM.service.ReportExportService;
import com.DM.CRM.service.ReportScheduleService;
import com.DM.CRM.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/**
 * Step 16 endpoints: performance report, report download and scheduled reports.
 * Controller only validates and calls one service method. All rules live in the services.
 * Fixed paths (performance, export, exports, schedules) come before any /{id}.
 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;
    private final ReportExportService exportService;
    private final ReportScheduleService scheduleService;

    public ReportController(ReportService reportService,
                            ReportExportService exportService,
                            ReportScheduleService scheduleService) {
        this.reportService = reportService;
        this.exportService = exportService;
        this.scheduleService = scheduleService;
    }

    @GetMapping("/performance")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN','CLIENT_VIEWER')")
    public ApiResponse<ReportPerformanceResponse> performance(
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success(reportService.performance(clientId, campaignId, from, to));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN','CLIENT_VIEWER')")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "pdf") String format,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long campaignId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        ReportFileResponse file = exportService.export(clientId, campaignId, from, to, format);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header("Content-Disposition", disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content());
    }

    @GetMapping("/exports")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN','CLIENT_VIEWER')")
    public ApiResponse<List<ExportJobResponse>> recentExports() {
        return ApiResponse.success(exportService.recent());
    }

    // ---------------------------------------------------------- scheduled reports

    @GetMapping("/schedules")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<List<ReportScheduleResponse>> schedules(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(scheduleService.list(clientId));
    }

    @PostMapping("/schedules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<ReportScheduleResponse> createSchedule(@Valid @RequestBody ReportScheduleRequest request) {
        return ApiResponse.success(scheduleService.create(request), "Report scheduled");
    }

    @DeleteMapping("/schedules/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<Void> deleteSchedule(@PathVariable Long id) {
        scheduleService.delete(id);
        return ApiResponse.success(null, "Scheduled report deleted");
    }
}