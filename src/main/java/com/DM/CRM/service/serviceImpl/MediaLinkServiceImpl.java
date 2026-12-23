package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.dto.responseDto.PublicMediaRef;
import com.DM.CRM.entity.MediaFile;
import com.DM.CRM.enums.MediaType;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.repository.MediaFileRepository;
import com.DM.CRM.service.MediaLinkService;
import com.DM.CRM.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

@Service
public class MediaLinkServiceImpl implements MediaLinkService {

    private static final String HMAC = "HmacSHA256";
    private static final Duration MIN_TTL = Duration.ofMinutes(1);
    private static final Duration MAX_TTL = Duration.ofDays(7);

    private final MediaFileRepository mediaFileRepository;
    private final byte[] secret;
    private final String baseUrl;

    public MediaLinkServiceImpl(MediaFileRepository mediaFileRepository,
                                SecurityProperties securityProperties,
                                @Value("${app.media.link-secret:}") String linkSecret,
                                @Value("${app.media.public-base-url:http://localhost:8110}") String baseUrl) {
        this.mediaFileRepository = mediaFileRepository;
        // without its own secret, a key is derived from the JWT secret, so the two are never the same value
        String key = (linkSecret == null || linkSecret.isBlank()) ? "media-link:" + securityProperties.jwtSecret() : linkSecret;
        this.secret = key.getBytes(StandardCharsets.UTF_8);
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    @Transactional(readOnly = true)
    public String createPublicUrl(Long mediaId, Duration ttl) {
        Long agencyId = TenantContext.requireAgencyId();
        // the lookup is limited to the current agency, so a media id of another agency is a 404 here
        MediaFile file = mediaFileRepository.findById(mediaId).orElseThrow(() -> new NotFoundException("File not found"));
        if (file.getMediaType() != MediaType.IMAGE && file.getMediaType() != MediaType.VIDEO) {
            throw new NotFoundException("Only pictures and videos can have a public link");
        }
        return baseUrl + "/public/media/" + token(agencyId, file.getId(), ttl, Instant.now());
    }

    @Override
    public PublicMediaRef resolve(String token) {
        return resolve(token, Instant.now());
    }

    /** Public so tests can pass a fixed clock. */
    public PublicMediaRef resolve(String token, Instant now) {
        try {
            String[] parts = token == null ? new String[0] : token.split("\\.");
            if (parts.length != 2) {
                throw bad();
            }
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] payloadBytes = decoder.decode(parts[0]);
            byte[] signature = decoder.decode(parts[1]);
            String payload = new String(payloadBytes, StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(sign(payload), signature)) {
                throw bad();
            }
            String[] fields = payload.split(":");
            if (fields.length != 3) {
                throw bad();
            }
            long expires = Long.parseLong(fields[2]);
            if (now.getEpochSecond() > expires) {
                throw bad();
            }
            return new PublicMediaRef(Long.parseLong(fields[0]), Long.parseLong(fields[1]));
        } catch (IllegalArgumentException ex) {
            // bad base64 or bad numbers
            throw bad();
        }
    }

    /** Public so tests can pass a fixed clock. */
    public String token(Long agencyId, Long mediaId, Duration ttl, Instant now) {
        Duration safe = ttl == null || ttl.compareTo(MIN_TTL) < 0 ? MIN_TTL : (ttl.compareTo(MAX_TTL) > 0 ? MAX_TTL : ttl);
        String payload = agencyId + ":" + mediaId + ":" + now.plus(safe).getEpochSecond();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + encoder.encodeToString(sign(payload));
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(secret, HMAC));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC is not available", ex);
        }
    }

    private static NotFoundException bad() {
        return new NotFoundException("Link not found");
    }
}
