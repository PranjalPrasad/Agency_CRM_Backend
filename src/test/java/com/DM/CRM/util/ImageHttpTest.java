package com.DM.CRM.util;

import com.DM.CRM.dto.responseDto.StoredImage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class ImageHttpTest {

    private static final StoredImage IMAGE = new StoredImage(new byte[]{1, 2, 3}, "image/png", "abc123");

    @Test
    void firstRequestGetsTheBytesWithEtagAndCacheControl() {
        ResponseEntity<byte[]> response = ImageHttp.respond(IMAGE, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsExactly(1, 2, 3);
        assertThat(response.getHeaders().getETag()).isEqualTo("\"abc123\"");
        assertThat(response.getHeaders().getContentType().toString()).isEqualTo("image/png");
        assertThat(response.getHeaders().getContentLength()).isEqualTo(3);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL)).contains("private").contains("max-age=300");
    }

    @Test
    void sameEtagGets304WithoutBody() {
        ResponseEntity<byte[]> response = ImageHttp.respond(IMAGE, "\"abc123\"");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_MODIFIED);
        assertThat(response.getBody()).isNull();
        assertThat(response.getHeaders().getETag()).isEqualTo("\"abc123\"");
    }

    @Test
    void otherEtagGetsTheBytesAgain() {
        assertThat(ImageHttp.respond(IMAGE, "\"old\"").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void matchingUnderstandsListsStarAndWeakMarker() {
        assertThat(ImageHttp.matches("\"x\", \"abc123\"", "\"abc123\"")).isTrue();
        assertThat(ImageHttp.matches("W/\"abc123\"", "\"abc123\"")).isTrue();
        assertThat(ImageHttp.matches("*", "\"abc123\"")).isTrue();
        assertThat(ImageHttp.matches("", "\"abc123\"")).isFalse();
        assertThat(ImageHttp.matches(null, "\"abc123\"")).isFalse();
    }
}
