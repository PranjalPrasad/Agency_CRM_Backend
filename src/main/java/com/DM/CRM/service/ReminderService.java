package com.DM.CRM.service;

/**
 * Step 19: invoice reminders and lead follow-up reminders. Called by InvoiceReminderJob and LeadFollowUpJob.
 * Messages go through NotificationService, so the channel table of Settings (in-app, email, WhatsApp) decides how they arrive.
 */
public interface ReminderService {

    /**
     * Marks late invoices Overdue, then sends "due soon" (remindBeforeDays before the due date) and
     * "overdue" (every overdueEveryDays days after it, for 60 days) messages. Dates come from the Invoicing settings.
     */
    String sendInvoiceReminders();

    /** One message per lead owner: how many open leads have a follow-up due today or earlier. */
    String sendLeadFollowUps();
}
