package com.DM.CRM.controller;

import org.springframework.web.bind.annotation.RequestParam;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.util.PageRequestFactory;
import com.DM.CRM.dto.requestDto.ExportRequestCreateRequest;
import com.DM.CRM.dto.requestDto.NotificationPrefsRequest;
import com.DM.CRM.dto.requestDto.SettingsUpdateRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ExportDownloadResponse;
import com.DM.CRM.dto.responseDto.ExportRequestResponse;
import com.DM.CRM.dto.responseDto.NotificationPrefResponse;
import com.DM.CRM.dto.responseDto.PublicSettingsResponse;
import com.DM.CRM.dto.responseDto.SettingSectionResponse;
import com.DM.CRM.dto.responseDto.SettingsResponse;
import com.DM.CRM.service.ExportRequestService;
import com.DM.CRM.service.NotificationPrefService;
import com.DM.CRM.service.SettingsService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Step 17 endpoints: settings, notification channels, data export.
 * Controller only validates and calls one service method. All rules live in the services.
 * Fixed paths (public, notification-prefs, export-requests) are matched before PUT /{section}.
 */
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;
    private final NotificationPrefService prefService;
    private final ExportRequestService exportService;

    public SettingsController(SettingsService settingsService,
                              NotificationPrefService prefService,
                              ExportRequestService exportService) {
        this.settingsService = settingsService;
        this.prefService = prefService;
        this.exportService = exportService;
    }

    @GetMapping
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<SettingsResponse> getAll() {
        return ApiResponse.success(settingsService.getAll());
    }

    @GetMapping("/public")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PublicSettingsResponse> publicSettings() {
        return ApiResponse.success(settingsService.publicSettings());
    }

    @PutMapping("/{section}")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<SettingSectionResponse> update(@PathVariable String section,
                                                      @Valid @RequestBody SettingsUpdateRequest request) {
        return ApiResponse.success(settingsService.update(section, request), "Settings saved");
    }

    // ---------------------------------------------------------- notification channels

    @GetMapping("/notification-prefs")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<List<NotificationPrefResponse>> notificationPrefs() {
        return ApiResponse.success(prefService.list());
    }

    @PutMapping("/notification-prefs")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<List<NotificationPrefResponse>> updateNotificationPrefs(
            @Valid @RequestBody NotificationPrefsRequest request) {
        return ApiResponse.success(prefService.update(request), "Notification settings saved");
    }

    // ---------------------------------------------------------- data export

    @GetMapping("/export-requests")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<PageResponse<ExportRequestResponse>> exportRequests(@RequestParam(defaultValue = "0") int page,
                                                                           @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(PageRequestFactory.slice(exportService.list(), page, size));
    }

    @PostMapping("/export-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<ExportRequestResponse> createExport(
            @Valid @RequestBody(required = false) ExportRequestCreateRequest request) {
        return ApiResponse.success(exportService.create(request), "Export requested");
    }

    @GetMapping("/export-requests/{id}/download")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ResponseEntity<Resource> downloadExport(@PathVariable Long id) {
        ExportDownloadResponse file = exportService.download(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .header("Content-Disposition", disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }
}