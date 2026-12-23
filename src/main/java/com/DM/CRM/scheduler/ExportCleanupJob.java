package com.DM.CRM.scheduler;

import com.DM.CRM.service.ExportRequestService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 3:00 am: deletes expired data-export files (Settings) and job history older than 90 days.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class ExportCleanupJob implements ScheduledJob {

    private static final int HISTORY_DAYS = 90;

    private final JobExecutor executor;
    private final ExportRequestService exportRequestService;
    private final JobRunGuard guard;

    public ExportCleanupJob(JobExecutor executor, ExportRequestService exportRequestService, JobRunGuard guard) {
        this.executor = executor;
        this.exportRequestService = exportRequestService;
        this.guard = guard;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 3, expireWork());
        // job history belongs to the platform, not to one agency: purge once a day (UTC)
        executor.execute(name() + "Purge", java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString(), purgeWork());
    }

    @Override
    public String name() {
        return "ExportCleanupJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, expireWork());
        executor.execute(name() + "Purge", runKey, purgeWork());
    }

    private JobWork expireWork() {
        return () -> "Export files expired " + exportRequestService.expireOld();
    }

    private JobWork purgeWork() {
        return () -> "Job history rows removed " + guard.purgeOlderThan(HISTORY_DAYS);
    }
}
