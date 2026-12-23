package com.DM.CRM.dto.responseDto;

/** What the login page may know before anyone signs in: name, logo and whether the workspace is suspended. */
public record PublicAgencyResponse(String name, String slug, String logoUrl, boolean suspended) {
}
