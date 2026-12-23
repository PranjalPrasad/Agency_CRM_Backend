package com.DM.CRM.dto.responseDto;

import com.DM.CRM.enums.AgencyStatus;

/** The signed-in user's agency. logoUrl stays null until the image module (F2) adds agency logos. */
public record AgencyResponse(
        Long id,
        String name,
        String slug,
        AgencyStatus status,
        boolean readOnly,
        String country,
        String currency,
        String timezone,
        String logoUrl) {
}
