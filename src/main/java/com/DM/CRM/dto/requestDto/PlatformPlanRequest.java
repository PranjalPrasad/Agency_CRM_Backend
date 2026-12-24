package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.Map;

/** Prices are keyed by ISO currency, for example INR. */
public record PlatformPlanRequest(
        @NotBlank @Size(max = 80) String name, @Size(max = 500) String description,
        @NotBlank @Pattern(regexp = "DRAFT|ACTIVE|ARCHIVED") String status,
        Boolean isPublic, Boolean popular, Boolean whiteLabel,
        @PositiveOrZero Integer trialDays, @PositiveOrZero BigDecimal yearlyDiscount,
        Map<String, @PositiveOrZero BigDecimal> prices,
        Map<String, @PositiveOrZero BigDecimal> extraClientRates,
        @PositiveOrZero Integer includedClients, @PositiveOrZero Integer maxUsers,
        @PositiveOrZero Integer maxAccounts, @PositiveOrZero Integer maxPosts) {
}