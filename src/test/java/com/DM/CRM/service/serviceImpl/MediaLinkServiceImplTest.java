package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.dto.responseDto.PublicMediaRef;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.repository.MediaFileRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** The signed public media link: right agency and file come back; anything changed or old is a 404. */
class MediaLinkServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

    private static MediaLinkServiceImpl service(String linkSecret) {
        SecurityProperties props = new SecurityProperties("test-secret-test-secret-test-secret-1234", "k", "iss", "totp", 15, 5, 7, 30, 5, 15);
        return new MediaLinkServiceImpl(mock(MediaFileRepository.class), props, linkSecret, "https://api.example.com/");
    }

    @Test
    void validTokenGivesBackAgencyAndMedia() {
        MediaLinkServiceImpl links = service("");
        String token = links.token(7L, 42L, Duration.ofHours(1), NOW);

        PublicMediaRef ref = links.resolve(token, NOW.plusSeconds(60));

        assertThat(ref.agencyId()).isEqualTo(7L);
        assertThat(ref.mediaId()).isEqualTo(42L);
    }

    @Test
    void expiredTokenIsNotFound() {
        MediaLinkServiceImpl links = service("");
        String token = links.token(7L, 42L, Duration.ofMinutes(5), NOW);

        assertThatThrownBy(() -> links.resolve(token, NOW.plus(Duration.ofMinutes(6)))).isInstanceOf(NotFoundException.class);
    }

    @Test
    void changingTheMediaIdBreaksTheSignature() {
        MediaLinkServiceImpl links = service("");
        String token = links.token(7L, 42L, Duration.ofHours(1), NOW);
        String signature = token.substring(token.indexOf('.') + 1);
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("7:43:9999999999".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThatThrownBy(() -> links.resolve(forgedPayload + "." + signature, NOW)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void tokenOfAnotherSecretIsNotFound() {
        String token = service("secret-one").token(7L, 42L, Duration.ofHours(1), NOW);

        assertThatThrownBy(() -> service("secret-two").resolve(token, NOW)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void garbageIsNotFound() {
        MediaLinkServiceImpl links = service("");
        for (String bad : new String[]{null, "", "abc", "a.b.c", "!!!.???", "."}) {
            assertThatThrownBy(() -> links.resolve(bad, NOW)).isInstanceOf(NotFoundException.class);
        }
    }

    @Test
    void timeToLiveIsLimitedToSevenDays() {
        MediaLinkServiceImpl links = service("");
        String token = links.token(7L, 42L, Duration.ofDays(365), NOW);

        assertThat(links.resolve(token, NOW.plus(Duration.ofDays(6)))).isNotNull();
        assertThatThrownBy(() -> links.resolve(token, NOW.plus(Duration.ofDays(8)))).isInstanceOf(NotFoundException.class);
    }
}
