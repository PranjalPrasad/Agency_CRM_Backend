package com.DM.CRM.util;

import java.security.SecureRandom;
import java.util.Base64;

/** Random one-time tokens for invite and forgot-password links. Only the SHA-256 hash is stored. */
public final class TokenGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private TokenGenerator() {
    }

    /** 256 bits of randomness, URL safe, no padding. */
    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
