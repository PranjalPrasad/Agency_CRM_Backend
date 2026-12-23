package com.DM.CRM.controller;

import org.springframework.web.bind.annotation.RequestHeader;

import org.springframework.http.ResponseEntity;

import com.DM.CRM.util.ImageHttp;

import com.DM.CRM.service.ProfileImageService;

import com.DM.CRM.dto.responseDto.AgencyResponse;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.PublicAgencyResponse;
import com.DM.CRM.service.AgencyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/agency/me: the signed-in user's agency (name, currency, time zone, read-only flag).
 * GET /api/public/agency-by-host: public, for the login page branding. No token needed (SecurityConfig).
 */
@RestController
public class AgencyController {

    private final AgencyService agencyService;
    private final ProfileImageService profileImageService;

    public AgencyController(AgencyService agencyService, ProfileImageService profileImageService) {
        this.agencyService = agencyService;
        this.profileImageService = profileImageService;
    }

    @GetMapping("/api/agency/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AgencyResponse> me() {
        return ApiResponse.success(agencyService.me());
    }

    /** host is optional: without it the Host header of the request is used. */
    @GetMapping("/api/public/agency-by-host")
    public ApiResponse<PublicAgencyResponse> byHost(@RequestParam(required = false) String host,
                                                    HttpServletRequest request) {
        String name = host != null && !host.isBlank() ? host : request.getServerName();
        return ApiResponse.success(agencyService.byHost(name));
    }

    /** The logo for the login page. Public, 320 px by default. host works like in agency-by-host. */
    @GetMapping("/api/public/agency-logo")
    public ResponseEntity<byte[]> publicLogo(@RequestParam(required = false) String host,
                                             @RequestParam(defaultValue = "true") boolean thumb,
                                             @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch,
                                             HttpServletRequest request) {
        String name = host != null && !host.isBlank() ? host : request.getServerName();
        // the agency must be set BEFORE the service call opens its transaction
        agencyService.enter(agencyService.publicAgencyIdByHost(name));
        return ImageHttp.respond(profileImageService.agencyLogo(thumb), ifNoneMatch);
    }
}
