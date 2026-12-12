package com.DM.CRM.dto.responseDto;

import java.time.Instant;

/** Answer of POST /users/{id}/invite. emailSent = false means the email provider failed: show the owner a warning. */
public record InviteResponse(
        Long userId,
        String email,
        Instant expiresAt,
        boolean emailSent) {
}
