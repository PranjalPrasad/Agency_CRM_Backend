package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.ProcessedImage;
import org.springframework.web.multipart.MultipartFile;

/**
 * Checks an uploaded picture and prepares it for the database: size limit, real type from the first bytes
 * (the file name and the browser's content type are ignored), picture size, resize of very large pictures,
 * 320 px thumbnail and SHA-256. Allowed: PNG, JPEG, WEBP, GIF.
 */
public interface ImageService {

    /** Throws a 400 (ValidationException) with a clear message when the picture must not be accepted. */
    ProcessedImage process(MultipartFile file);

    /** Same checks for bytes that are already in memory (used by the disk-to-database migration). */
    ProcessedImage process(byte[] bytes, String label);

    /** png, jpg, gif or webp from the first bytes, or null when it is none of them. */
    String detectExtension(byte[] bytes);
}
