package com.DM.CRM.scheduler;

import com.DM.CRM.service.DailyDigestService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 8:00 am: one summary email for each Owner and Manager (pending approvals, follow-ups, overdue invoices).
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class DailyDigestJob implements ScheduledJob {

    private final JobExecutor executor;
    private final DailyDigestService digestService;

    public DailyDigestJob(JobExecutor executor, DailyDigestService digestService) {
        this.executor = executor;
        this.digestService = digestService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 8, work());
    }

    @Override
    public String name() {
        return "DailyDigestJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> digestService.sendDigests();
    }
}
