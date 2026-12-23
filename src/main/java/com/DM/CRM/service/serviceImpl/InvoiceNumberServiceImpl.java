package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.config.InvoiceProperties;
import com.DM.CRM.entity.InvoiceSequence;
import com.DM.CRM.enums.InvoiceDocType;
import com.DM.CRM.repository.InvoiceSequenceRepository;
import com.DM.CRM.service.InvoiceNumberService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Step 15: invoice numbers. The sequence row is read with a row lock (SELECT ... FOR UPDATE), so two people creating
 * an invoice at the same moment wait for each other and get different numbers. The lock is released when the
 * surrounding transaction commits. A cancelled invoice keeps its number (GST rules do not allow reusing it).
 */
@Service
@Transactional
public class InvoiceNumberServiceImpl implements InvoiceNumberService {

    private final InvoiceSequenceRepository sequenceRepository;
    private final InvoiceProperties invoiceProperties;

    public InvoiceNumberServiceImpl(InvoiceSequenceRepository sequenceRepository, InvoiceProperties invoiceProperties) {
        this.sequenceRepository = sequenceRepository;
        this.invoiceProperties = invoiceProperties;
    }

    @Override
    public String next(InvoiceDocType docType, LocalDate issueDate) {
        String fyLabel = financialYear(issueDate);
        sequenceRepository.createIfMissing(com.DM.CRM.tenant.TenantContext.requireAgencyId(), docType.name(), fyLabel);
        InvoiceSequence sequence = sequenceRepository.findByDocTypeAndFyLabel(docType, fyLabel)
                .orElseThrow(() -> new IllegalStateException("Invoice sequence row is missing"));
        long number = sequence.getLastNumber() + 1;
        sequence.setLastNumber(number);
        sequenceRepository.save(sequence);

        String prefix = docType == InvoiceDocType.INVOICE ? invoiceProperties.invoicePrefix() : invoiceProperties.proformaPrefix();
        return prefix + "/" + fyLabel + "/" + String.format("%04d", number);
    }

    /** 2026-27 for any date from 1 April 2026 to 31 March 2027. */
    static String financialYear(LocalDate date) {
        int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        return startYear + "-" + String.format("%02d", (startYear + 1) % 100);
    }
}