package com.DM.CRM.dto.responseDto;

import java.time.Instant;

public record ClientTimelineResponse(Long id, Instant createdAt, String user, String type, String note) {
}