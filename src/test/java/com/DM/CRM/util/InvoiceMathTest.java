package com.DM.CRM.util;

import com.DM.CRM.enums.InvoiceStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GST and TDS maths. The main case is the example from the build guide:
 * 22,000 + 2 x 3,500 = 29,000, GST 18% = 5,220, total 34,220, TDS 10% on 29,000 = 2,900 (cut before GST), net 31,320.
 */
class InvoiceMathTest {

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    private static List<InvoiceLineInput> guideExample() {
        return List.of(
                new InvoiceLineInput(d("1"), d("22000"), d("18")),
                new InvoiceLineInput(d("2"), d("3500"), d("18")));
    }

    @Test
    void guideExampleWithinTheSameState() {
        InvoiceTotals totals = InvoiceMath.calculate(guideExample(), d("10"), true);

        assertThat(totals.subtotal()).isEqualByComparingTo("29000.00");
        assertThat(totals.gst()).isEqualByComparingTo("5220.00");
        assertThat(totals.cgst()).isEqualByComparingTo("2610.00");
        assertThat(totals.sgst()).isEqualByComparingTo("2610.00");
        assertThat(totals.igst()).isEqualByComparingTo("0.00");
        assertThat(totals.total()).isEqualByComparingTo("34220.00");
        assertThat(totals.tdsAmount()).isEqualByComparingTo("2900.00");
        assertThat(totals.netPayable()).isEqualByComparingTo("31320.00");
    }

    @Test
    void guideExampleBetweenStatesUsesIgst() {
        InvoiceTotals totals = InvoiceMath.calculate(guideExample(), d("10"), false);

        assertThat(totals.igst()).isEqualByComparingTo("5220.00");
        assertThat(totals.cgst()).isEqualByComparingTo("0.00");
        assertThat(totals.sgst()).isEqualByComparingTo("0.00");
        assertThat(totals.total()).isEqualByComparingTo("34220.00");
    }

    @Test
    void everyLineGetsItsOwnAmounts() {
        InvoiceTotals totals = InvoiceMath.calculate(guideExample(), d("10"), true);

        assertThat(totals.lines()).hasSize(2);
        assertThat(totals.lines().get(0).lineTotal()).isEqualByComparingTo("22000.00");
        assertThat(totals.lines().get(0).gstAmount()).isEqualByComparingTo("3960.00");
        assertThat(totals.lines().get(1).lineTotal()).isEqualByComparingTo("7000.00");
        assertThat(totals.lines().get(1).gstAmount()).isEqualByComparingTo("1260.00");
    }

    @Test
    void tdsIsTakenOnTheSubtotalNotOnTheTotalWithGst() {
        InvoiceTotals totals = InvoiceMath.calculate(guideExample(), d("10"), true);

        // 10% of 34,220 would be 3,422. The rule is 10% of 29,000.
        assertThat(totals.tdsAmount()).isNotEqualByComparingTo("3422.00");
        assertThat(totals.tdsAmount()).isEqualByComparingTo("2900.00");
    }

    @Test
    void noTdsMeansNetPayableEqualsTotal() {
        InvoiceTotals none = InvoiceMath.calculate(guideExample(), null, true);
        InvoiceTotals zero = InvoiceMath.calculate(guideExample(), BigDecimal.ZERO, true);

        assertThat(none.tdsAmount()).isEqualByComparingTo("0.00");
        assertThat(none.netPayable()).isEqualByComparingTo(none.total());
        assertThat(zero.netPayable()).isEqualByComparingTo(zero.total());
    }

    @Test
    void cgstPlusSgstAlwaysEqualsGstEvenWithOddPaise() {
        // GST of Rs 0.05 at 18% is 0.009 -> 0.01, which cannot be split in two equal halves
        List<InvoiceLineInput> oddLine = List.of(new InvoiceLineInput(d("1"), d("0.05"), d("18")));

        InvoiceTotals totals = InvoiceMath.calculate(oddLine, null, true);

        assertThat(totals.cgst().add(totals.sgst())).isEqualByComparingTo(totals.gst());
    }

    @Test
    void balanceNeverGoesBelowZero() {
        assertThat(InvoiceMath.balance(d("1000"), d("400"))).isEqualByComparingTo("600.00");
        assertThat(InvoiceMath.balance(d("1000"), d("1200"))).isEqualByComparingTo("0.00");
    }

    @Test
    void statusFollowsPaymentsAndDueDate() {
        LocalDate today = LocalDate.of(2026, 12, 12);
        LocalDate future = today.plusDays(5);
        LocalDate past = today.minusDays(1);

        assertThat(InvoiceMath.statusFor(d("1000"), d("1000"), past, today)).isEqualTo(InvoiceStatus.PAID);
        assertThat(InvoiceMath.statusFor(d("1000"), d("0"), past, today)).isEqualTo(InvoiceStatus.OVERDUE);
        assertThat(InvoiceMath.statusFor(d("1000"), d("300"), future, today)).isEqualTo(InvoiceStatus.PARTIALLY_PAID);
        assertThat(InvoiceMath.statusFor(d("1000"), d("0"), future, today)).isEqualTo(InvoiceStatus.SENT);
        assertThat(InvoiceMath.statusFor(d("1000"), d("0"), today, today)).isEqualTo(InvoiceStatus.SENT);
    }
}
