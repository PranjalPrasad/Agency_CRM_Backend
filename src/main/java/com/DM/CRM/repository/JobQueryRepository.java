package com.DM.CRM.repository;

import com.DM.CRM.entity.Campaign;
import com.DM.CRM.entity.Invoice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only lists for the scheduled jobs (no client scope: jobs work for the whole agency).
 * Extends Repository (not JpaRepository), so it cannot save or delete.
 */
public interface JobQueryRepository extends Repository<Campaign, Long> {

    /** Meta campaigns that exist on Meta and have an ad account: running, paused, or finished within the last days. */
    @Query("select c from Campaign c where c.platform = com.DM.CRM.enums.Platform.META "
            + "and c.externalCampaignId is not null and c.adAccountId is not null "
            + "and (c.status in (com.DM.CRM.enums.CampaignStatus.ACTIVE, com.DM.CRM.enums.CampaignStatus.PAUSED) "
            + "     or (c.status = com.DM.CRM.enums.CampaignStatus.COMPLETED and c.endDate >= :since))")
    List<Campaign> findMetaCampaignsToSync(@Param("since") LocalDate since);

    /** Tax invoices that still have money to pay (sent, partly paid or overdue) with a due date on or before the date. */
    @Query("select i from Invoice i where i.docType = com.DM.CRM.enums.InvoiceDocType.INVOICE "
            + "and i.status in (com.DM.CRM.enums.InvoiceStatus.SENT, com.DM.CRM.enums.InvoiceStatus.PARTIALLY_PAID, "
            + "com.DM.CRM.enums.InvoiceStatus.OVERDUE) and i.dueDate <= :until")
    List<Invoice> findOpenInvoicesDueBy(@Param("until") LocalDate until);
}
