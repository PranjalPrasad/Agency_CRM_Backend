package com.DM.CRM.dto.responseDto;

/** Which clients have a logo, without reading the image bytes. */
public record ClientLogoVersion(Long clientId, String sha256) {
}