package com.DM.CRM.scheduler;

import com.DM.CRM.service.MetricsSyncService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 6:00 am (India time): pulls spend, clicks and leads of Meta campaigns for the last 3 days.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class MetricsSyncJob implements ScheduledJob {

    private final JobExecutor executor;
    private final MetricsSyncService metricsSyncService;

    public MetricsSyncJob(JobExecutor executor, MetricsSyncService metricsSyncService) {
        this.executor = executor;
        this.metricsSyncService = metricsSyncService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 6, work());
    }

    @Override
    public String name() {
        return "MetricsSyncJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> metricsSyncService.syncMetrics(DateTimeUtil.today().minusDays(2), DateTimeUtil.today());
    }
}
