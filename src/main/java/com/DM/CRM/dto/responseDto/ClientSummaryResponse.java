package com.DM.CRM.dto.responseDto;

/** The five cards above the client table. Archived clients are not counted. */
public record ClientSummaryResponse(long total, long active, long paused, long delayed, long newThisMonth) {
}