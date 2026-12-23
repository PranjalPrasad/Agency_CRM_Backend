package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.OptionResponse;
import com.DM.CRM.service.OptionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class OptionController {

    private static final String STAFF = "hasAnyRole('AGENCY_ADMIN','EXECUTIVE','DESIGNER','ACCOUNTANT')";

    private final OptionService optionService;

    public OptionController(OptionService optionService) {
        this.optionService = optionService;
    }

    @GetMapping("/api/users/options")
    @PreAuthorize(STAFF)
    public ApiResponse<List<OptionResponse>> users(@RequestParam(required = false) String q) {
        return ApiResponse.success(optionService.users(q));
    }

    @GetMapping("/api/clients/options")
    @PreAuthorize(STAFF)
    public ApiResponse<List<OptionResponse>> clients(@RequestParam(required = false) String q) {
        return ApiResponse.success(optionService.clients(q));
    }
}