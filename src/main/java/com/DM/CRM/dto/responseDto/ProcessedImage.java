package com.DM.CRM.dto.responseDto;

/**
 * An uploaded image after ImageService has checked and prepared it.
 * thumbnail is null when the picture is already small (or a WEBP, which Java cannot resize): the original is shown instead.
 */
public record ProcessedImage(
        byte[] data,
        byte[] thumbnail,
        String contentType,
        String thumbContentType,
        String extension,
        int width,
        int height,
        long sizeBytes,
        String sha256) {
}
