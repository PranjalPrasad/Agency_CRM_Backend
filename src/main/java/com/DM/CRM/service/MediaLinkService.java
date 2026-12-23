package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.PublicMediaRef;

import java.time.Duration;

/**
 * Signed, expiring public links for media. Instagram, LinkedIn and Facebook download a picture or video from a public
 * URL; a file in the database or in private storage has none. The link carries one agency and one media id,
 * is signed with HMAC-SHA256 and stops working after its time to live. It cannot be changed to open another file.
 */
public interface MediaLinkService {

    /** Full URL for a media file of the CURRENT agency (pictures and videos only). ttl is limited to 1 minute .. 7 days. */
    String createPublicUrl(Long mediaId, Duration ttl);

    /** Checks signature and expiry. Throws NotFoundException (the same answer for every kind of bad link). */
    PublicMediaRef resolve(String token);
}
