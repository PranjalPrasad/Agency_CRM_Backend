package com.DM.CRM.dto.responseDto;

import com.DM.CRM.enums.MediaType;

import java.time.Instant;
import java.util.List;

/**
 * downloadUrl and thumbnailUrl are API paths. They need the Authorization header, so the browser
 * must fetch them with the token (see js/api.js) and not use them directly in an img or video tag.
 * thumbnailUrl is null when the file has no thumbnail (videos, documents, svg).
 * imageUrl and thumbUrl are the picture endpoints (ETag, 304): null for files that are not shown as pictures.
 * Neither the list nor the detail answer ever contains image bytes.
 */
public record MediaFileResponse(
        Long id,
        Long clientId,
        Long folderId,
        String folderName,
        String name,
        MediaType mediaType,
        String typeLabel,
        String contentType,
        long sizeBytes,
        Integer width,
        Integer height,
        String meta,
        List<String> tags,
        String downloadUrl,
        String thumbnailUrl,
        Long uploadedById,
        String uploadedByName,
        Instant createdAt,
        Instant updatedAt,
        String imageUrl,
        String thumbUrl) {
}
