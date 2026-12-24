package com.DM.CRM.dto.responseDto;

import java.math.BigDecimal;

/** Numbers shown in the client table. */
public record ClientStatsResponse(long campaigns, BigDecimal spend, long leads) {
}