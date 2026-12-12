package com.DM.CRM.scheduler;

import com.DM.CRM.service.ReminderService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 9:30 am: tells each lead owner how many follow-ups are due. Follow-ups are dates (not times), so once a day is enough; hourly would only repeat the same message.
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class LeadFollowUpJob implements ScheduledJob {

    private final JobExecutor executor;
    private final ReminderService reminderService;

    public LeadFollowUpJob(JobExecutor executor, ReminderService reminderService) {
        this.executor = executor;
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "0 30 9 * * *", zone = "Asia/Kolkata")
    public void scheduled() {
        run(DateTimeUtil.today().toString());
    }

    @Override
    public String name() {
        return "LeadFollowUpJob";
    }

    @Override
    public void run(String runKey) {
        executor.execute(name(), runKey, () -> reminderService.sendLeadFollowUps());
    }
}
