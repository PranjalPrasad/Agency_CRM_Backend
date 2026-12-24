package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.*;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.LoginResponse;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.service.AuthService;
import com.DM.CRM.service.SignupService;
import com.DM.CRM.tenant.PublicTenantEntry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@PreAuthorize("permitAll()")
public class PublicSignupController {

    private final SignupService signupService;
    private final AuthService authService;
    private final PublicTenantEntry tenantEntry;
    private final Map<String, Integer> signups = new ConcurrentHashMap<>();
    private volatile long signupHour;

    public PublicSignupController(SignupService signupService, AuthService authService, PublicTenantEntry tenantEntry) {
        this.signupService = signupService;
        this.authService = authService;
        this.tenantEntry = tenantEntry;
    }

    @GetMapping("/api/public/subdomain-available")
    public ApiResponse<Map<String, Boolean>> available(@RequestParam String name) {
        return ApiResponse.success(Map.of("available", signupService.available(name)));
    }

    @PostMapping("/api/agencies/signup")
    public ApiResponse<Void> signup(@Valid @RequestBody SignupRequest request, HttpServletRequest http) {
        // 5 per address per hour. In memory: resets on restart.
        limit(http);
        signupService.signup(request);
        return ApiResponse.success(null, "Workspace created. Check your email to activate it.");
    }

    @GetMapping("/api/auth/verify-email")
    public ApiResponse<Void> verifyEmail(@RequestParam String token) {
        signupService.verifyEmail(token);
        return ApiResponse.success(null, "Email verified");
    }

    @PostMapping("/api/auth/resend-verification")
    public ApiResponse<Void> resend(@RequestBody Map<String, String> body, HttpServletRequest http) {
        limit(http);
        String email = body.get("email");
        if (email != null && !email.isBlank()) {
            signupService.resendVerification(email);
        }
        return ApiResponse.success(null, "If the account needs it, a new link was sent.");
    }

    /** 5 per address per hour. In memory: resets on restart. */
    private void limit(HttpServletRequest http) {
        long hour = Instant.now().getEpochSecond() / 3600;
        if (hour != signupHour) {
            signups.clear();
            signupHour = hour;
        }
        if (signups.merge(http.getRemoteAddr(), 1, Integer::sum) > 5) {
            throw new AppException("RATE_LIMITED", "Too many tries. Try again later.", HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    @GetMapping("/api/auth/invite-info")
    public ApiResponse<Map<String, String>> inviteInfo(@RequestParam String token) {
        return ApiResponse.success(signupService.inviteInfo(token));
    }

    @PostMapping("/api/auth/accept-invite")
    public ApiResponse<LoginResponse> accept(@Valid @RequestBody AcceptInviteRequest request, HttpServletRequest http) {
        tenantEntry.forResetOrInviteToken(request.token());
        String email = signupService.renameInvitee(request.token(), request.name());
        authService.resetPassword(new ResetPasswordRequest(request.token(), request.password()));
        return ApiResponse.success(authService.login(new LoginRequest(email, request.password()),
                http.getRemoteAddr(), http.getHeader("User-Agent")));
    }
}