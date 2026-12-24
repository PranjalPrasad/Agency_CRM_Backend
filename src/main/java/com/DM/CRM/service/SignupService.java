package com.DM.CRM.service;

import com.DM.CRM.dto.requestDto.SignupRequest;

import java.util.Map;

public interface SignupService {

    boolean available(String subdomain);

    void signup(SignupRequest request);

    Map<String, String> inviteInfo(String token);

    /** Saves the name and returns the invited user's email. */
    String renameInvitee(String token, String name);

    void verifyEmail(String token);

    void resendVerification(String email);
}