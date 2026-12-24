package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ClientBulkRequest;
import com.DM.CRM.dto.requestDto.ClientNoteRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ClientHistoryResponse;
import com.DM.CRM.dto.responseDto.ClientSideResponse;
import com.DM.CRM.dto.responseDto.ClientSummaryResponse;
import com.DM.CRM.dto.responseDto.ClientTimelineResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.service.ClientHistoryService;
import com.DM.CRM.service.ClientProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Summary cards, history, timeline, side panel and bulk delete of the client screens. */
@RestController
@RequestMapping("/api/clients")
public class ClientProfileController {

    private static final String STAFF = "hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','ACCOUNTANT')";
    private static final String EDIT = "hasAnyRole('AGENCY_ADMIN','EXECUTIVE')";

    private final ClientProfileService profileService;
    private final ClientHistoryService historyService;

    public ClientProfileController(ClientProfileService profileService, ClientHistoryService historyService) {
        this.profileService = profileService;
        this.historyService = historyService;
    }

    @GetMapping("/summary")
    @PreAuthorize(STAFF)
    public ApiResponse<ClientSummaryResponse> summary() {
        return ApiResponse.success(profileService.summary());
    }

    @GetMapping("/history")
    @PreAuthorize(STAFF)
    public ApiResponse<PageResponse<ClientHistoryResponse>> history(@RequestParam(required = false) Long clientId,
                                                                    @RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(historyService.history(clientId, page, size));
    }

    @GetMapping("/{id}/summary")
    @PreAuthorize(STAFF)
    public ApiResponse<ClientSideResponse> side(@PathVariable Long id) {
        return ApiResponse.success(profileService.side(id));
    }

    @GetMapping("/{id}/timeline")
    @PreAuthorize(STAFF)
    public ApiResponse<PageResponse<ClientTimelineResponse>> timeline(@PathVariable Long id,
                                                                      @RequestParam(required = false) String q,
                                                                      @RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(profileService.timeline(id, q, page, size));
    }

    /** The history box posts to /notes, the detail page to /timeline: same thing. */
    @PostMapping({"/{id}/notes", "/{id}/timeline"})
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(EDIT)
    public ApiResponse<Void> addNote(@PathVariable Long id, @Valid @RequestBody ClientNoteRequest request) {
        profileService.addNote(id, request);
        return ApiResponse.success(null, "Note added");
    }

    @PostMapping("/bulk-delete")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<Integer> bulkDelete(@Valid @RequestBody ClientBulkRequest request) {
        return ApiResponse.success(profileService.archive(request.ids()), "Deleted");
    }
}