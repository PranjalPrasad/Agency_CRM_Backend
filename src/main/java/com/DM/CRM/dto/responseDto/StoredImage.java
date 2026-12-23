package com.DM.CRM.dto.responseDto;

/**
 * Image bytes read from a blob table, with what the controller needs for the HTTP answer.
 * etag is opaque (a SHA-256 for database images). Never put this record into a JSON answer.
 */
public record StoredImage(byte[] bytes, String contentType, String etag) {
}
