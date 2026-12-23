package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.MediaFolderRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.MediaFolderResponse;
import com.DM.CRM.service.MediaFolderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Step 8 endpoints: media folders. Controller only validates and calls one service method.
 */
@RestController
@RequestMapping("/api")
public class MediaFolderController {

    private final MediaFolderService mediaFolderService;

    public MediaFolderController(MediaFolderService mediaFolderService) {
        this.mediaFolderService = mediaFolderService;
    }

    @GetMapping("/clients/{clientId}/media-folders")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<MediaFolderResponse>> list(@PathVariable Long clientId) {
        return ApiResponse.success(mediaFolderService.list(clientId));
    }

    @PostMapping("/clients/{clientId}/media-folders")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<MediaFolderResponse> create(@PathVariable Long clientId, @Valid @RequestBody MediaFolderRequest request) {
        return ApiResponse.success(mediaFolderService.create(clientId, request), "Folder created");
    }

    @PutMapping("/media-folders/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<MediaFolderResponse> rename(@PathVariable Long id, @Valid @RequestBody MediaFolderRequest request) {
        return ApiResponse.success(mediaFolderService.rename(id, request), "Folder renamed");
    }

    @DeleteMapping("/media-folders/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        mediaFolderService.delete(id);
        return ApiResponse.success(null, "Folder deleted");
    }
}