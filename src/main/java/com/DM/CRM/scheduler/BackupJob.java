package com.DM.CRM.scheduler;

import com.DM.CRM.service.BackupService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 2:00 am: database backup with mysqldump (only when app.backup.enabled=true).
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class BackupJob implements ScheduledJob {

    private final JobExecutor executor;
    private final BackupService backupService;

    public BackupJob(JobExecutor executor, BackupService backupService) {
        this.executor = executor;
        this.backupService = backupService;
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        run(DateTimeUtil.today().toString());
    }

    @Override
    public String name() {
        return "BackupJob";
    }

    @Override
    public void run(String runKey) {
        executor.execute(name(), runKey, () -> backupService.backup());
    }
}
