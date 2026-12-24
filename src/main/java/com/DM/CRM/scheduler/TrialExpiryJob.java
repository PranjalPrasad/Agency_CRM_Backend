package com.DM.CRM.scheduler;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** An ended trial becomes read-only. Agencies with no end date are not touched. */
@Component
public class TrialExpiryJob {

    private final JdbcTemplate jdbc;

    public TrialExpiryJob(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(cron = "0 15 * * * *")
    public void run() {
        jdbc.update("update agencies set status = 'SUSPENDED', updated_at = utc_timestamp(6) "
                + "where status = 'TRIAL' and platform_owner = 0 and trial_ends_at < utc_timestamp(6)");
    }
}