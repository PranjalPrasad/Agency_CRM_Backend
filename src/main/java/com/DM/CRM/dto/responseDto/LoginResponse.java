package com.DM.CRM.dto.responseDto;

import com.DM.CRM.enums.Role;

import java.util.Map;

/** Login and MFA answer. When mfaRequired is true only mfaToken is filled. */
public record LoginResponse(
        boolean mfaRequired,
        String mfaToken,
        String token,
        String refreshToken,
        long expiresInSeconds,
        LoginUser user,
        LoginAgency agency,
        Map<String, Boolean> flags) {

    public record LoginUser(Long id, String name, String email, Role role, Long clientId) {
    }

    public record LoginAgency(Long id, String name, String status, String currency, String timeZone,
                              String country, String logoPath) {
    }
}