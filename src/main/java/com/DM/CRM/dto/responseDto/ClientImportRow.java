package com.DM.CRM.dto.responseDto;

/** One valid row of the client sheet. Also what is stored between preview and commit. */
public record ClientImportRow(
        String name,
        String contactName,
        String plan,
        String industry,
        String country,
        String currency,
        String status,
        String phone,
        String email,
        String website,
        String timeZone,
        String managerId,
        String startDate,
        String endDate) {
}