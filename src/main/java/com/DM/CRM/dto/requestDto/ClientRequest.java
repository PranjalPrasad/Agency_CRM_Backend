package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The "data" part of Add / Edit client.
 * Rule for every optional field: not sent (null) = keep the saved value, "" = clear it.
 * The form does not send email, website or address, so an edit must not wipe them.
 * managerId and the dates are text so that "" from an empty control is accepted.
 */
public record ClientRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 80) String industry,
        @Size(max = 120) String contactName,
        @Pattern(regexp = "^$|^\\+?[0-9\\- ]{7,19}$", message = "Phone must have 7 to 20 digits") String phone,
        @Email @Size(max = 190) String email,
        @Size(max = 190) String website,
        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "GSTIN format is not valid") String gstin,
        @Size(max = 255) String address,
        @Size(max = 80) String city,
        @Size(max = 80) String state,
        @Size(max = 255) String serviceScope,
        @Size(max = 60) String paymentMethod,
        @Pattern(regexp = "^$|^[0-9]{1,18}$", message = "Manager is not valid") String managerId,
        @Size(max = 20) String status,
        @Pattern(regexp = "^$|^[A-Z]{2}$", message = "Country must be a 2 letter code") String country,
        @Pattern(regexp = "^$|^[A-Z]{3}$", message = "Currency must be a 3 letter code") String currency,
        @Size(max = 60) String timeZone,
        @Size(max = 80) String businessType,
        @Size(max = 60) String plan,
        @Size(max = 40) String taxId,
        @Pattern(regexp = "^$|^https?://.+", message = "Link must start with http:// or https://") @Size(max = 500) String packageLink,
        @Size(max = 10) String startDate,
        @Size(max = 10) String endDate,
        @Size(max = 10) String clientSince) {
}