package com.DM.CRM.controller;

import com.DM.CRM.util.PageRequestFactory;
import com.DM.CRM.dto.requestDto.CreativeCommentRequest;
import com.DM.CRM.dto.requestDto.CreativeDecisionRequest;
import com.DM.CRM.dto.requestDto.CreativeRequest;
import com.DM.CRM.dto.requestDto.CreativeUpdateRequest;
import com.DM.CRM.dto.requestDto.CreativeVersionRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.CreativeCommentResponse;
import com.DM.CRM.dto.responseDto.CreativeDetailResponse;
import com.DM.CRM.dto.responseDto.CreativeHistoryResponse;
import com.DM.CRM.dto.responseDto.CreativeResponse;
import com.DM.CRM.dto.responseDto.CreativeStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.CreativeFormat;
import com.DM.CRM.enums.CreativeStatus;
import com.DM.CRM.service.CreativeService;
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
 * Step 9 endpoints: creatives, versions, client approval, comments, history.
 * Controller only validates and calls one service method. All rules live in CreativeService.
 */
@RestController
@RequestMapping("/api/creatives")
public class CreativeController {

    private final CreativeService creativeService;

    public CreativeController(CreativeService creativeService) {
        this.creativeService = creativeService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<CreativeResponse>> list(@RequestParam(required = false) Long clientId,
                                                            @RequestParam(required = false) CreativeStatus status,
                                                            @RequestParam(required = false) CreativeFormat format,
                                                            @RequestParam(required = false) Long campaignId,
                                                            @RequestParam(required = false) String q,
                                                            @RequestParam(defaultValue = "new") String sort,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(creativeService.list(clientId, status, format, campaignId, q, sort, page, size));
    }

    @GetMapping("/stats")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CreativeStatsResponse> stats(@RequestParam(required = false) Long clientId) {
        return ApiResponse.success(creativeService.stats(clientId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<CreativeResponse> create(@Valid @RequestBody CreativeRequest request) {
        return ApiResponse.success(creativeService.create(request), "Creative created");
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CreativeDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(creativeService.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<CreativeResponse> update(@PathVariable Long id, @Valid @RequestBody CreativeUpdateRequest request) {
        return ApiResponse.success(creativeService.update(id, request), "Creative updated");
    }

    @PostMapping("/{id}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<CreativeResponse> newVersion(@PathVariable Long id, @Valid @RequestBody CreativeVersionRequest request) {
        return ApiResponse.success(creativeService.newVersion(id, request), "New version sent for approval");
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<CreativeResponse> submit(@PathVariable Long id) {
        return ApiResponse.success(creativeService.submit(id), "Sent for approval");
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CreativeResponse> approve(@PathVariable Long id,
                                                 @Valid @RequestBody(required = false) CreativeDecisionRequest request) {
        return ApiResponse.success(creativeService.approve(id, request), "Creative approved");
    }

    @PostMapping("/{id}/request-changes")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','CLIENT_ADMIN')")
    public ApiResponse<CreativeResponse> requestChanges(@PathVariable Long id,
                                                        @Valid @RequestBody CreativeDecisionRequest request) {
        return ApiResponse.success(creativeService.requestChanges(id, request), "Changes requested");
    }

    @PostMapping("/{id}/remind")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER')")
    public ApiResponse<Void> remind(@PathVariable Long id) {
        creativeService.remind(id);
        return ApiResponse.success(null, "Reminder sent");
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<CreativeCommentResponse> addComment(@PathVariable Long id, @Valid @RequestBody CreativeCommentRequest request) {
        return ApiResponse.success(creativeService.addComment(id, request), "Comment added");
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<CreativeHistoryResponse>> history(@PathVariable Long id,
                                                                      @RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(PageRequestFactory.slice(creativeService.history(id), page, size));
    }
}