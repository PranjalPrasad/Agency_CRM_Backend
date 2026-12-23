package com.DM.CRM.dto.requestDto;

import jakarta.validation.constraints.Size;

/** The JSON part ("data") of a media upload. Both fields are optional. The files travel in the "files" part. */
public record MediaUploadRequest(
        Long folderId,
        @Size(max = 500) String tags) {
}
