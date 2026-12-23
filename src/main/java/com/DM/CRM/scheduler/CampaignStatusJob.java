package com.DM.CRM.scheduler;

import com.DM.CRM.service.CampaignAutomationService;
import com.DM.CRM.util.DateTimeUtil;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every hour at :05: completes campaigns whose end date has passed and starts scheduled campaigns whose start date has come.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class CampaignStatusJob implements ScheduledJob {

    private static final DateTimeFormatter HOUR_KEY = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH");

    private final JobExecutor executor;
    private final CampaignAutomationService automationService;

    public CampaignStatusJob(JobExecutor executor, CampaignAutomationService automationService) {
        this.executor = executor;
        this.automationService = automationService;
    }

    @Scheduled(cron = "0 5 * * * *", zone = "UTC")
    public void scheduled() {
        run(LocalDateTime.now(java.time.ZoneOffset.UTC).truncatedTo(ChronoUnit.HOURS).format(HOUR_KEY));
    }

    @Override
    public String name() {
        return "CampaignStatusJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> automationService.run();
    }
}
