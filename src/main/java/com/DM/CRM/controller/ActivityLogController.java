package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ActivityResponse;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.Role;
import com.DM.CRM.repository.ActivityRepository;
import com.DM.CRM.security.CurrentUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneOffset;

@RestController
public class ActivityLogController {

    private final ActivityRepository repository;
    private final CurrentUserService currentUser;
    private final boolean showPlatform;

    public ActivityLogController(ActivityRepository repository, CurrentUserService currentUser,
                                 @Value("${app.activity.show-platform-actions:false}") boolean showPlatform) {
        this.repository = repository;
        this.currentUser = currentUser;
        this.showPlatform = showPlatform;
    }

    /** Agency admin: whole own agency. Other staff: own rows only, whatever userId they send. */
    @GetMapping("/api/activity")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','ACCOUNTANT')")
    public ApiResponse<PageResponse<ActivityResponse>> list(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        boolean admin = currentUser.getAuthUser().getRole() == Role.AGENCY_ADMIN;
        return ApiResponse.success(repository.search(currentUser.getAgencyId(),
                admin ? userId : currentUser.getUserId(), !showPlatform, start(from), end(to), page, size));
    }

    @GetMapping("/api/admin/activity")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<PageResponse<ActivityResponse>> all(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(repository.search(agencyId, userId, false, start(from), end(to), page, size));
    }

    private static Timestamp start(LocalDate day) {
        return day == null ? null : Timestamp.from(day.atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    private static Timestamp end(LocalDate day) {
        return day == null ? null : start(day.plusDays(1));
    }
}