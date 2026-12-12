package com.DM.CRM.service;

import java.time.LocalDate;

/**
 * Step 19: pulls spend, impressions, clicks and leads of Meta campaigns into campaign_metrics.
 * Called by MetricsSyncJob. No sign-in needed (it is the system, not a user).
 * Google Ads is not synced yet: GoogleAdsProvider has no insights call. Add it there first.
 */
public interface MetricsSyncService {

    /** Syncs the days from..to (both included). Returns a one-line summary with counts. */
    String syncMetrics(LocalDate from, LocalDate to);
}
