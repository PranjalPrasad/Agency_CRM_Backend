package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.NotificationCountResponse;
import com.DM.CRM.dto.responseDto.NotificationResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.service.NotificationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 7 endpoints: the bell icon in the top bar. Every user sees only their own notifications.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<NotificationResponse>> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                                @RequestParam(required = false) NotificationType type,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(notificationService.list(unreadOnly, type, page, size));
    }

    @GetMapping("/unread-count")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<NotificationCountResponse> unreadCount() {
        return ApiResponse.success(notificationService.unreadCount());
    }

    @PatchMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<NotificationResponse> markRead(@PathVariable Long id) {
        return ApiResponse.success(notificationService.markRead(id), "Marked as read");
    }

    @PostMapping("/read-all")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<NotificationCountResponse> markAllRead() {
        return ApiResponse.success(notificationService.markAllRead(), "All marked as read");
    }

    @PostMapping("/test")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<NotificationCountResponse> sendTest() {
        return ApiResponse.success(notificationService.sendTest(), "Test notification sent");
    }
}