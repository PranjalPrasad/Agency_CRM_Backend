package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.AddonRequest;
import com.DM.CRM.dto.responseDto.AddonResponse;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.service.AddonService;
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

/** Step 14 endpoints: add-ons. Controller only validates and calls one service method. */
@RestController
@RequestMapping("/api/addons")
public class AddonController {

    private final AddonService addonService;

    public AddonController(AddonService addonService) {
        this.addonService = addonService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE','ACCOUNTANT')")
    public ApiResponse<List<AddonResponse>> list(@RequestParam(defaultValue = "false") boolean includeInactive) {
        return ApiResponse.success(addonService.list(includeInactive));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<AddonResponse> create(@Valid @RequestBody AddonRequest request) {
        return ApiResponse.success(addonService.create(request), "Add-on created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<AddonResponse> update(@PathVariable Long id, @Valid @RequestBody AddonRequest request) {
        return ApiResponse.success(addonService.update(id, request), "Add-on updated");
    }
}