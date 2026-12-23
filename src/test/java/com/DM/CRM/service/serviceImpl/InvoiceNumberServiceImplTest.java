package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.InvoiceProperties;
import com.DM.CRM.entity.InvoiceSequence;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.repository.InvoiceSequenceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Invoice numbers: PREFIX/financial-year/4 digits, counting up, one counter for each document type and financial year.
 * Same package as the class, because financialYear is package-private.
 */
@ExtendWith(MockitoExtension.class)
class InvoiceNumberServiceImplTest {

    @Mock
    private InvoiceSequenceRepository sequenceRepository;

    @org.junit.jupiter.api.BeforeEach
    void enterAgency() {
        com.DM.CRM.tenant.TenantContext.set(1L, java.time.ZoneOffset.UTC);
    }

    @org.junit.jupiter.api.AfterEach
    void leaveAgency() {
        com.DM.CRM.tenant.TenantContext.clear();
    }

    private InvoiceNumberServiceImpl service() {
        return new InvoiceNumberServiceImpl(sequenceRepository, new InvoiceProperties("KM", "PI", 15, "998361", "terms"));
    }

    private static InvoiceSequence sequence(InvoiceDocType type, String fy, long last) {
        InvoiceSequence sequence = new InvoiceSequence();
        sequence.setDocType(type);
        sequence.setFyLabel(fy);
        sequence.setLastNumber(last);
        return sequence;
    }

    @Test
    void financialYearStartsInApril() {
        assertThat(InvoiceNumberServiceImpl.financialYear(LocalDate.of(2026, 4, 1))).isEqualTo("2026-27");
        assertThat(InvoiceNumberServiceImpl.financialYear(LocalDate.of(2026, 12, 12))).isEqualTo("2026-27");
        assertThat(InvoiceNumberServiceImpl.financialYear(LocalDate.of(2027, 3, 31))).isEqualTo("2026-27");
        assertThat(InvoiceNumberServiceImpl.financialYear(LocalDate.of(2026, 3, 31))).isEqualTo("2025-26");
        assertThat(InvoiceNumberServiceImpl.financialYear(LocalDate.of(2026, 1, 15))).isEqualTo("2025-26");
    }

    @Test
    void nextNumberCountsUpAndIsPaddedToFourDigits() {
        InvoiceSequence sequence = sequence(InvoiceDocType.INVOICE, "2026-27", 4);
        when(sequenceRepository.findByDocTypeAndFyLabel(InvoiceDocType.INVOICE, "2026-27")).thenReturn(Optional.of(sequence));

        InvoiceNumberServiceImpl service = service();
        String first = service.next(InvoiceDocType.INVOICE, LocalDate.of(2026, 12, 12));
        String second = service.next(InvoiceDocType.INVOICE, LocalDate.of(2026, 12, 13));

        assertThat(first).isEqualTo("KM/2026-27/0005");
        assertThat(second).isEqualTo("KM/2026-27/0006");
        assertThat(sequence.getLastNumber()).isEqualTo(6);
        verify(sequenceRepository, times(2)).createIfMissing(1L, "INVOICE", "2026-27");
    }

    @Test
    void proformaUsesItsOwnPrefixAndCounter() {
        InvoiceSequence sequence = sequence(InvoiceDocType.PROFORMA, "2026-27", 0);
        when(sequenceRepository.findByDocTypeAndFyLabel(InvoiceDocType.PROFORMA, "2026-27")).thenReturn(Optional.of(sequence));

        String number = service().next(InvoiceDocType.PROFORMA, LocalDate.of(2026, 6, 1));

        assertThat(number).isEqualTo("PI/2026-27/0001");
    }

    @Test
    void aNewFinancialYearStartsAtOneAgain() {
        InvoiceSequence sequence = sequence(InvoiceDocType.INVOICE, "2027-28", 0);
        when(sequenceRepository.findByDocTypeAndFyLabel(InvoiceDocType.INVOICE, "2027-28")).thenReturn(Optional.of(sequence));

        String number = service().next(InvoiceDocType.INVOICE, LocalDate.of(2027, 4, 1));

        assertThat(number).isEqualTo("KM/2027-28/0001");
    }
}
