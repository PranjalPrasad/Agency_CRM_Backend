package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.UserClientAccessRequest;
import com.DM.CRM.dto.requestDto.UserRequest;
import com.DM.CRM.dto.requestDto.UserStatusRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.InviteResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.dto.responseDto.UserClientAccessResponse;
import com.DM.CRM.dto.responseDto.UserResponse;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/users. Leave the password out of POST to send an invite email instead.
 * The role matrix is in RoleMatrixController (GET /api/roles/matrix).
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<PageResponse<UserResponse>> list(@RequestParam(required = false) String q,
                                                        @RequestParam(required = false) Role role,
                                                        @RequestParam(required = false) EntityStatus status,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(userService.list(q, role, status, page, size));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('AGENCY_ADMIN','EXECUTIVE')")
    public ApiResponse<UserResponse> get(@PathVariable Long id) {
        return ApiResponse.success(userService.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<UserResponse> create(@Valid @RequestBody UserRequest request) {
        return ApiResponse.success(userService.create(request), "User created");
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<UserResponse> update(@PathVariable Long id, @Valid @RequestBody UserRequest request) {
        return ApiResponse.success(userService.update(id, request), "User updated");
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<UserResponse> changeStatus(@PathVariable Long id, @Valid @RequestBody UserStatusRequest request) {
        return ApiResponse.success(userService.changeStatus(id, request), "Status updated");
    }

    @PostMapping("/{id}/invite")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<InviteResponse> invite(@PathVariable Long id) {
        InviteResponse response = userService.invite(id);
        return ApiResponse.success(response, response.emailSent() ? "Invite sent" : "Invite saved, but the email could not be sent");
    }

    @PutMapping("/{id}/clients")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<UserClientAccessResponse> assignClients(@PathVariable Long id,
                                                               @Valid @RequestBody UserClientAccessRequest request) {
        return ApiResponse.success(userService.assignClients(id, request), "Client access saved");
    }
}