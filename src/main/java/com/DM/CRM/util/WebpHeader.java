package com.DM.CRM.util;

import java.nio.charset.StandardCharsets;

/**
 * Reads the picture size of a WEBP file from its header. Java's ImageIO cannot read WEBP, and WEBP is an allowed image type.
 * Handles the three WEBP variants: lossy (VP8), lossless (VP8L) and extended (VP8X). Returns null when the header is not valid.
 */
public final class WebpHeader {

    private WebpHeader() {
    }

    /** Returns {width, height}, or null when the bytes are not a readable WEBP header. */
    public static int[] readSize(byte[] b) {
        if (b == null || b.length < 30 || !ascii(b, 0, "RIFF") || !ascii(b, 8, "WEBP")) {
            return null;
        }
        String chunk = new String(b, 12, 4, StandardCharsets.US_ASCII);
        int width;
        int height;
        switch (chunk) {
            case "VP8X" -> {
                width = 1 + le24(b, 24);
                height = 1 + le24(b, 27);
            }
            case "VP8 " -> {
                // frame tag (3 bytes), start code 9D 01 2A, then 14-bit width and height
                if (u(b, 23) != 0x9D || u(b, 24) != 0x01 || u(b, 25) != 0x2A) {
                    return null;
                }
                width = le16(b, 26) & 0x3FFF;
                height = le16(b, 28) & 0x3FFF;
            }
            case "VP8L" -> {
                if (u(b, 20) != 0x2F) {
                    return null;
                }
                long bits = (long) u(b, 21) | ((long) u(b, 22) << 8) | ((long) u(b, 23) << 16) | ((long) u(b, 24) << 24);
                width = 1 + (int) (bits & 0x3FFF);
                height = 1 + (int) ((bits >> 14) & 0x3FFF);
            }
            default -> {
                return null;
            }
        }
        return width > 0 && height > 0 ? new int[]{width, height} : null;
    }

    private static int u(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static int le16(byte[] b, int i) {
        return u(b, i) | (u(b, i + 1) << 8);
    }

    private static int le24(byte[] b, int i) {
        return u(b, i) | (u(b, i + 1) << 8) | (u(b, i + 2) << 16);
    }

    private static boolean ascii(byte[] b, int offset, String text) {
        for (int i = 0; i < text.length(); i++) {
            if (b[offset + i] != (byte) text.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
