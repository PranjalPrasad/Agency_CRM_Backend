package com.DM.CRM.controller;

import org.springframework.web.bind.annotation.RequestHeader;

import org.springframework.web.bind.annotation.RequestPart;

import com.DM.CRM.util.ImageHttp;

import com.DM.CRM.dto.requestDto.MediaUploadRequest;

import com.DM.CRM.dto.requestDto.MediaFileUpdateRequest;
import com.DM.CRM.dto.requestDto.MediaMoveRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.MediaDownloadResponse;
import com.DM.CRM.dto.responseDto.MediaFileResponse;
import com.DM.CRM.dto.responseDto.MediaStatsResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.enums.MediaType;
import com.DM.CRM.service.MediaFileService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Step 8 endpoints: media files. Controller only validates and calls one service method.
 * Files are never served without the access check (it runs inside MediaFileService).
 */
@RestController
@RequestMapping("/api")
public class MediaFileController {

    private final MediaFileService mediaFileService;

    public MediaFileController(MediaFileService mediaFileService) {
        this.mediaFileService = mediaFileService;
    }

    @GetMapping("/clients/{clientId}/media")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<MediaFileResponse>> list(@PathVariable Long clientId,
                                                             @RequestParam(required = false) String q,
                                                             @RequestParam(required = false) Long folderId,
                                                             @RequestParam(required = false) MediaType type,
                                                             @RequestParam(defaultValue = "new") String sort,
                                                             @RequestParam(defaultValue = "0") int page,
                                                             @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(mediaFileService.list(clientId, q, folderId, type, sort, page, size));
    }

    @GetMapping("/clients/{clientId}/media/stats")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<MediaStatsResponse> stats(@PathVariable Long clientId) {
        return ApiResponse.success(mediaFileService.stats(clientId));
    }

    @PostMapping(value = "/clients/{clientId}/media", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<List<MediaFileResponse>> upload(@PathVariable Long clientId,
                                                       @RequestPart(value = "data", required = false) @Valid MediaUploadRequest data,
                                                       @RequestPart("files") List<MultipartFile> files) {
        Long folderId = data == null ? null : data.folderId();
        String tags = data == null ? null : data.tags();
        return ApiResponse.success(mediaFileService.upload(clientId, folderId, tags, files), "Files uploaded");
    }

    @PatchMapping("/clients/{clientId}/media/move")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<List<MediaFileResponse>> move(@PathVariable Long clientId, @Valid @RequestBody MediaMoveRequest request) {
        return ApiResponse.success(mediaFileService.move(clientId, request), "Files moved");
    }

    @GetMapping("/media/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<MediaFileResponse> get(@PathVariable Long id) {
        return ApiResponse.success(mediaFileService.get(id));
    }

    @PatchMapping("/media/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<MediaFileResponse> update(@PathVariable Long id, @Valid @RequestBody MediaFileUpdateRequest request) {
        return ApiResponse.success(mediaFileService.update(id, request), "File updated");
    }

    @DeleteMapping("/media/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','CLIENT_ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        mediaFileService.delete(id);
        return ApiResponse.success(null, "File deleted");
    }

    /** inline=true shows safe images, video and pdf in the browser. Everything else is always a download. */
    @GetMapping("/media/{id}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> download(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean inline) {
        return stream(mediaFileService.download(id, inline));
    }

    @GetMapping("/media/{id}/thumbnail")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> thumbnail(@PathVariable Long id) {
        return stream(mediaFileService.thumbnail(id));
    }

    /** The picture in full size. Sends an ETag; a repeat request with If-None-Match gets 304. */
    @GetMapping("/media/{id}/image")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> image(@PathVariable Long id,
                                        @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ImageHttp.respond(mediaFileService.image(id), ifNoneMatch);
    }

    /** 320 px thumbnail (the original when the picture is already small). */
    @GetMapping("/media/{id}/thumb")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> thumb(@PathVariable Long id,
                                        @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return ImageHttp.respond(mediaFileService.thumb(id), ifNoneMatch);
    }

    private ResponseEntity<Resource> stream(MediaDownloadResponse file) {
        ContentDisposition disposition = (file.inline() ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }
}