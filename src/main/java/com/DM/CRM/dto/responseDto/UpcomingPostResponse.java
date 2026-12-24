package com.DM.CRM.dto.responseDto;

import java.time.Instant;

/** Filled when the posts module exists. */
public record UpcomingPostResponse(Long id, String caption, Instant scheduledAt) {
}