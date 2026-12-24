package com.DM.CRM.dto.responseDto;

import java.time.Instant;

public record PendingApprovalResponse(Long id, String title, Instant requestedAt) {
}