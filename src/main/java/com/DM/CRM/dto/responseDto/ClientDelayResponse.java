package com.DM.CRM.dto.responseDto;

import java.time.LocalDate;

public record ClientDelayResponse(long days, LocalDate endDate) {
}