package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.MfaResendRequest;
import com.DM.CRM.tenant.PublicTenantEntry;

import com.DM.CRM.dto.requestDto.ForgotPasswordRequest;
import com.DM.CRM.dto.requestDto.LoginRequest;
import com.DM.CRM.dto.requestDto.MfaSecretRequest;
import com.DM.CRM.dto.requestDto.MfaVerifyRequest;
import com.DM.CRM.dto.requestDto.RefreshTokenRequest;
import com.DM.CRM.dto.requestDto.ResetPasswordRequest;
import com.DM.CRM.dto.responseDto.*;
import com.DM.CRM.service.AuthService;
import com.DM.CRM.service.LoginAttemptService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public: login, mfa/verify, refresh, forgot-password, reset-password (see SecurityConfig).
 * Everything else needs a token.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginAttemptService loginAttemptService;
    private final PublicTenantEntry tenantEntry;

    public AuthController(AuthService authService, LoginAttemptService loginAttemptService,
                          PublicTenantEntry tenantEntry) {
        this.authService = authService;
        this.loginAttemptService = loginAttemptService;
        this.tenantEntry = tenantEntry;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        tenantEntry.forLogin(request.email());
        return ApiResponse.success(authService.login(request, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @PostMapping({"/mfa", "/mfa/verify"})
    public ApiResponse<LoginResponse> verifyMfa(@Valid @RequestBody MfaVerifyRequest request, HttpServletRequest http) {
        tenantEntry.forMfaToken(request.mfaToken());
        return ApiResponse.success(authService.verifyMfa(request, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    /** Codes come from an authenticator app, so nothing is sent. This only checks that the step is still open. */
    @PostMapping("/mfa/resend")
    public ApiResponse<Void> resendMfa(@Valid @RequestBody MfaResendRequest request) {
        tenantEntry.forMfaToken(request.mfaToken());
        return ApiResponse.success(null, "Open your authenticator app for the current code.");
    }

    @PostMapping("/mfa/setup")
    public ApiResponse<MfaSecretResponse> setupMfa() {
        return ApiResponse.success(authService.setupMfa());
    }

    @PostMapping("/mfa/enable")
    public ApiResponse<MfaSecretResponse> enableMfa(@Valid @RequestBody MfaSecretRequest request) {
        return ApiResponse.success(authService.enableMfa(request), "Two-step login is on");
    }

    @PostMapping("/refresh")
    public ApiResponse<RefreshTokenResponse> refresh(@Valid @RequestBody RefreshTokenRequest request, HttpServletRequest http) {
        tenantEntry.forRefreshToken(request.refreshToken());
        return ApiResponse.success(authService.refresh(request, http.getRemoteAddr(), http.getHeader("User-Agent")));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ApiResponse.success(null, "Signed out");
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        tenantEntry.forForgotPassword(request.email());
        authService.forgotPassword(request);
        return ApiResponse.success(null, "If this email belongs to an account, a reset link is on its way.");
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        tenantEntry.forResetOrInviteToken(request.token());
        authService.resetPassword(request);
        return ApiResponse.success(null, "Password saved. You can sign in now.");
    }

    @GetMapping("/me")
    public ApiResponse<UserResponse> me() {
        return ApiResponse.success(authService.me());
    }

    @GetMapping("/login-attempts")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<PageResponse<LoginAttemptResponse>> loginAttempts(@RequestParam(required = false) String email,
                                                                         @RequestParam(defaultValue = "0") int page,
                                                                         @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(loginAttemptService.list(email, page, size));
    }
}