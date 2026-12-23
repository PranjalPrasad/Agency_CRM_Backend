package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.InvoiceDocType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Running number per document type and financial year. Read with a row lock so numbers never repeat.
 */
@Entity
@Table(name = "invoice_sequences")
public class InvoiceSequence extends TenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 10)
    private InvoiceDocType docType;

    @Column(name = "fy_label", nullable = false, length = 7)
    private String fyLabel;

    @Column(name = "last_number", nullable = false)
    private long lastNumber;

    public InvoiceSequence() {
    }

    public InvoiceDocType getDocType() { return docType; }
    public void setDocType(InvoiceDocType docType) { this.docType = docType; }

    public String getFyLabel() { return fyLabel; }
    public void setFyLabel(String fyLabel) { this.fyLabel = fyLabel; }

    public long getLastNumber() { return lastNumber; }
    public void setLastNumber(long lastNumber) { this.lastNumber = lastNumber; }
}