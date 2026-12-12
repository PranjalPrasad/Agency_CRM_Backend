package com.DM.CRM.service;


import com.DM.CRM.dto.requestDto.ForgotPasswordRequest;
import com.DM.CRM.dto.requestDto.LoginRequest;
import com.DM.CRM.dto.requestDto.MfaSecretRequest;
import com.DM.CRM.dto.requestDto.MfaVerifyRequest;
import com.DM.CRM.dto.requestDto.RefreshTokenRequest;
import com.DM.CRM.dto.requestDto.ResetPasswordRequest;
import com.DM.CRM.dto.responseDto.LoginResponse;
import com.DM.CRM.dto.responseDto.MfaSecretResponse;
import com.DM.CRM.dto.responseDto.RefreshTokenResponse;
import com.DM.CRM.dto.responseDto.UserResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request, String ipAddress, String userAgent);

    LoginResponse verifyMfa(MfaVerifyRequest request, String ipAddress, String userAgent);

    RefreshTokenResponse refresh(RefreshTokenRequest request, String ipAddress, String userAgent);

    void logout(RefreshTokenRequest request);

    UserResponse me();

    /** Starts MFA setup for the signed-in user: new secret + QR code. MFA is not on yet. */
    MfaSecretResponse setupMfa();

    /** Turns MFA on after the user proves the first code. */
    MfaSecretResponse enableMfa(MfaSecretRequest request);

    /** Always finishes quietly, so nobody can find out which emails exist. Sends a link only to a known, usable account. */
    void forgotPassword(ForgotPasswordRequest request);

    /** Sets a new password from a reset link or an invite link. Unlocks the account and signs it out everywhere. */
    void resetPassword(ResetPasswordRequest request);
}
