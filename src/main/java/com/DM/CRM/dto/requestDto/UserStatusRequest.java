package com.DM.CRM.dto.requestDto;

import com.DM.CRM.enums.EntityStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PATCH /users/{id}/status. Allowed values: ACTIVE, DISABLED. */
public record UserStatusRequest(
        @NotNull EntityStatus status,
        @Size(max = 300) String reason) {
}
