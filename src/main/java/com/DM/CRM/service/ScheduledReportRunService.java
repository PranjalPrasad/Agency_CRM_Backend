package com.DM.CRM.service;

/**
 * Step 19: sends the saved reports (Reports, Scheduled reports) whose date has come. Called by ScheduledReportJob.
 * The email holds the numbers as a table (EmailMessage has no attachment yet). After a send the next run date moves forward,
 * so running twice on the same day sends nothing twice.
 */
public interface ScheduledReportRunService {

    String runDue();
}
