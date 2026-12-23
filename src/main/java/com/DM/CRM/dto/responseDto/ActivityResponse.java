package com.DM.CRM.dto.responseDto;

import java.time.Instant;

public record ActivityResponse(Long agencyId, Long userId, String userName, String role, String action,
                               String path, String ip, Instant createdAt) {
}