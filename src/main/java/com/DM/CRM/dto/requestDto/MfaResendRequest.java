package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.NotBlank;

public record MfaResendRequest(@NotBlank String mfaToken) {
}