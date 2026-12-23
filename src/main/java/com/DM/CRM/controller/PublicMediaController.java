package com.DM.CRM.controller;

import com.DM.CRM.dto.responseDto.MediaDownloadResponse;
import com.DM.CRM.dto.responseDto.PublicMediaRef;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.service.MediaFileService;
import com.DM.CRM.service.MediaLinkService;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * GET /public/media/{token}: no login. For Instagram, LinkedIn, Facebook and YouTube, which fetch media from a URL.
 * The signed token says which agency and which file; anything wrong with it is a plain 404.
 */
@RestController
public class PublicMediaController {

    private final MediaLinkService mediaLinkService;
    private final MediaFileService mediaFileService;
    private final AgencyService agencyService;

    public PublicMediaController(MediaLinkService mediaLinkService, MediaFileService mediaFileService,
                                 AgencyService agencyService) {
        this.mediaLinkService = mediaLinkService;
        this.mediaFileService = mediaFileService;
        this.agencyService = agencyService;
    }

    @GetMapping("/public/media/{token}")
    public ResponseEntity<Resource> get(@PathVariable String token) {
        PublicMediaRef ref = mediaLinkService.resolve(token);
        // the agency must be set BEFORE the service call opens its transaction (Hibernate reads it at that moment)
        agencyService.enter(ref.agencyId());
        MediaDownloadResponse file = mediaFileService.publicFile(ref.mediaId());

        ContentDisposition disposition = (file.inline() ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .body(file.resource());
    }
}
