package com.DM.CRM.controller;
import com.DM.CRM.dto.requestDto.AuditLogRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.AuditLogResponse;
import com.DM.CRM.dto.responseDto.AuditVerifyResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.service.AuditLogService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Owner only. Read and verify. There is no POST, PUT, PATCH or DELETE here, by design.
 */
@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<PageResponse<AuditLogResponse>> list(
            @RequestParam(required = false) AuditCategory category,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AuditLogRequest filter = new AuditLogRequest(category, userId, clientId, from, to, page, size);
        return ApiResponse.success(auditLogService.list(filter));
    }

    @GetMapping("/verify")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<AuditVerifyResponse> verify() {
        return ApiResponse.success(auditLogService.verify());
    }
}