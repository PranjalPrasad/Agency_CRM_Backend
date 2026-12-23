package com.DM.CRM.scheduler;

import com.DM.CRM.service.ScheduledReportRunService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 7:00 am: emails the saved reports whose date has come.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledReportJob implements ScheduledJob {

    private final JobExecutor executor;
    private final ScheduledReportRunService reportRunService;

    public ScheduledReportJob(JobExecutor executor, ScheduledReportRunService reportRunService) {
        this.executor = executor;
        this.reportRunService = reportRunService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 7, work());
    }

    @Override
    public String name() {
        return "ScheduledReportJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> reportRunService.runDue();
    }
}
