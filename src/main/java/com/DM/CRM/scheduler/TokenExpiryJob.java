package com.DM.CRM.scheduler;

import com.DM.CRM.service.TokenExpiryService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 6:30 am: marks ad-account logins that expire within 7 days or have expired, and warns the team.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class TokenExpiryJob implements ScheduledJob {

    private final JobExecutor executor;
    private final TokenExpiryService tokenExpiryService;

    public TokenExpiryJob(JobExecutor executor, TokenExpiryService tokenExpiryService) {
        this.executor = executor;
        this.tokenExpiryService = tokenExpiryService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 6, work());
    }

    @Override
    public String name() {
        return "TokenExpiryJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> tokenExpiryService.checkTokens();
    }
}
