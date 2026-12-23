package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.RoleMatrixResponse;
import com.DM.CRM.service.RoleMatrixService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/roles/matrix: the "Access by module" table. */
@RestController
@RequestMapping("/api/roles")
public class RoleMatrixController {

    private final RoleMatrixService roleMatrixService;

    public RoleMatrixController(RoleMatrixService roleMatrixService) {
        this.roleMatrixService = roleMatrixService;
    }

    @GetMapping("/matrix")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<RoleMatrixResponse> matrix() {
        return ApiResponse.success(roleMatrixService.getMatrix());
    }
}