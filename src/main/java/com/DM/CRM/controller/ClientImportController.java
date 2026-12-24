package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.ImportCommitRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.ImportCommitResponse;
import com.DM.CRM.dto.responseDto.ImportPreviewResponse;
import com.DM.CRM.service.ClientImportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Paths used by component/import.js with type CLIENTS. Other types get their own controller. */
@RestController
@RequestMapping("/api/import/CLIENTS")
@PreAuthorize("hasRole('AGENCY_ADMIN')")
public class ClientImportController {

    private final ClientImportService importService;

    public ClientImportController(ClientImportService importService) {
        this.importService = importService;
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"clients-template.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(importService.template());
    }

    @PostMapping(value = "/preview", consumes = "multipart/form-data")
    public ApiResponse<ImportPreviewResponse> preview(@RequestPart("file") MultipartFile file) {
        return ApiResponse.success(importService.preview(file));
    }

    @PostMapping("/commit")
    public ApiResponse<ImportCommitResponse> commit(@Valid @RequestBody ImportCommitRequest request) {
        return ApiResponse.success(importService.commit(request.importId()), "Imported");
    }
}