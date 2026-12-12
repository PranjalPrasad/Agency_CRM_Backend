package com.DM.CRM.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Same state = CGST + SGST. Different state = IGST. The first two digits of the GSTIN are the state code.
 */
class GstUtilTest {

    @Test
    void sameStateCodeIsIntraState() {
        assertThat(GstUtil.isIntraState("27ABCDE1234F1Z5", "Maharashtra", "27PQRSX9876L1Z2", "Anywhere")).isTrue();
    }

    @Test
    void differentStateCodeIsInterState() {
        assertThat(GstUtil.isIntraState("27ABCDE1234F1Z5", "Maharashtra", "29PQRSX9876L1Z2", "Karnataka")).isFalse();
    }

    @Test
    void gstinWinsOverTheStateName() {
        // the names say "same state" but the GSTIN codes differ: the GSTIN is what the tax law uses
        assertThat(GstUtil.isIntraState("27ABCDE1234F1Z5", "Gujarat", "24PQRSX9876L1Z2", "Gujarat")).isFalse();
    }

    @Test
    void withoutGstinTheStateNamesAreComparedIgnoringCaseAndSpaces() {
        assertThat(GstUtil.isIntraState(null, "Maharashtra", "", "  maharashtra ")).isTrue();
        assertThat(GstUtil.isIntraState(null, "Maharashtra", null, "Goa")).isFalse();
    }

    @Test
    void whenNothingIsKnownItIsTreatedAsIntraState() {
        assertThat(GstUtil.isIntraState(null, null, null, null)).isTrue();
    }

    @Test
    void aGstinThatDoesNotStartWithTwoDigitsFallsBackToTheNames() {
        assertThat(GstUtil.isIntraState("ABCDE1234F1Z5", "Goa", "27PQRSX9876L1Z2", "Goa")).isTrue();
    }
}
