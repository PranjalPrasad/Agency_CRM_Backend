package com.DM.CRM.dto.responseDto;

import com.DM.CRM.enums.EntityStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Client as the screens read it. manager is {id, name}; logoPath is null when there is no logo. */
public record ClientResponse(
        Long id,
        String name,
        String industry,
        String contactName,
        String phone,
        String email,
        String website,
        String gstin,
        String address,
        String city,
        String state,
        String serviceScope,
        String paymentMethod,
        Long managerId,
        OptionResponse manager,
        EntityStatus status,
        String statusLabel,
        LocalDate clientSince,
        Instant createdAt,
        String country,
        String currency,
        String timeZone,
        String businessType,
        String plan,
        String taxId,
        String packageLink,
        LocalDate startDate,
        LocalDate endDate,
        long delayDays,
        String logoPath,
        List<String> channels,
        ClientStatsResponse stats) {
}