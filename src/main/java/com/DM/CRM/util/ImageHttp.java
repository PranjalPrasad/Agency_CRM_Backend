package com.DM.CRM.util;

import com.DM.CRM.dto.responseDto.StoredImage;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Duration;

/**
 * The HTTP answer for a picture: Content-Type, Content-Length, ETag and Cache-Control.
 * When the browser sends the ETag it already has (If-None-Match), the answer is 304 with no body.
 */
public final class ImageHttp {

    private ImageHttp() {
    }

    public static ResponseEntity<byte[]> respond(StoredImage image, String ifNoneMatch) {
        String etag = "\"" + image.etag() + "\"";
        // private: the picture needs the login token, so shared caches must not keep it. The browser keeps it 5 minutes
        // and then asks again with the ETag (cheap 304).
        CacheControl cache = CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate().mustRevalidate();
        if (matches(ifNoneMatch, etag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(etag)
                    .cacheControl(cache)
                    .build();
        }
        return ResponseEntity.ok()
                .eTag(etag)
                .cacheControl(cache)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.bytes().length)
                .body(image.bytes());
    }

    /** True when the If-None-Match header names this ETag (or is "*"). A weak marker W/ is ignored. */
    static boolean matches(String ifNoneMatch, String etag) {
        if (ifNoneMatch == null || ifNoneMatch.isBlank()) {
            return false;
        }
        for (String part : ifNoneMatch.split(",")) {
            String token = part.trim();
            if (token.equals("*")) {
                return true;
            }
            if (token.startsWith("W/")) {
                token = token.substring(2);
            }
            if (token.equals(etag)) {
                return true;
            }
        }
        return false;
    }
}
