package com.DM.CRM.dto.responseDto;

/** Answer after a logo or avatar upload. URLs need the login token: load them with KunashApi.blobUrl. */
public record ImageInfoResponse(String imageUrl, String thumbUrl, String contentType, long sizeBytes, int width, int height) {
}
