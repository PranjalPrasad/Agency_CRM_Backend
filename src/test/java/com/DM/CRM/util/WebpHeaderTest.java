package com.DM.CRM.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebpHeaderTest {

    private static byte[] base(String chunk) {
        byte[] b = new byte[40];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, b, 8, 4);
        System.arraycopy(chunk.getBytes(StandardCharsets.US_ASCII), 0, b, 12, 4);
        return b;
    }

    @Test
    void extendedVariant() {
        byte[] b = base("VP8X");
        b[24] = (byte) 0xFF; b[25] = 0x00; b[26] = 0x00;   // width - 1 = 255
        b[27] = (byte) 0x7F; b[28] = 0x00; b[29] = 0x00;   // height - 1 = 127
        assertThat(WebpHeader.readSize(b)).containsExactly(256, 128);
    }

    @Test
    void lossyVariant() {
        byte[] b = base("VP8 ");
        b[23] = (byte) 0x9D; b[24] = 0x01; b[25] = 0x2A;
        b[26] = (byte) 0x20; b[27] = 0x03;                  // 800
        b[28] = (byte) 0x58; b[29] = 0x02;                  // 600
        assertThat(WebpHeader.readSize(b)).containsExactly(800, 600);
    }

    @Test
    void losslessVariant() {
        byte[] b = base("VP8L");
        b[20] = 0x2F;
        long bits = (99) | ((long) 49 << 14);               // width 100, height 50
        b[21] = (byte) bits; b[22] = (byte) (bits >> 8); b[23] = (byte) (bits >> 16); b[24] = (byte) (bits >> 24);
        assertThat(WebpHeader.readSize(b)).containsExactly(100, 50);
    }

    @Test
    void notAWebpGivesNull() {
        assertThat(WebpHeader.readSize("not a webp file at all, definitely not".getBytes(StandardCharsets.US_ASCII))).isNull();
        assertThat(WebpHeader.readSize(new byte[5])).isNull();
        assertThat(WebpHeader.readSize(null)).isNull();
    }
}
