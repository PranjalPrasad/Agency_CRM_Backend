package com.DM.CRM.dto.responseDto;

import java.time.LocalDateTime;

/** One run of a scheduled job. status is STARTED, DONE or FAILED. Times are database server time. */
public record JobRunResponse(
        String jobName,
        String runKey,
        String status,
        LocalDateTime startedAt,
        LocalDateTime finishedAt,
        String message) {
}
