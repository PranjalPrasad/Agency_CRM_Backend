package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /auth/forgot-password. */
public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = 190) String email) {
}
