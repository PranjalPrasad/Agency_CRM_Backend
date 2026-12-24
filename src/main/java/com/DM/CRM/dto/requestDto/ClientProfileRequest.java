package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.*;

import java.time.LocalDate;

public record ClientProfileRequest(
        @Pattern(regexp = "[A-Z]{2}") String country, @Pattern(regexp = "[A-Z]{3}") String currency,
        @Size(max = 60) String timeZone, @Size(max = 80) String businessType,
        LocalDate projectStart, LocalDate projectEnd, @PositiveOrZero Integer delayDays,
        @Size(max = 500) @Pattern(regexp = "https?://.+") String packageLink) {
}