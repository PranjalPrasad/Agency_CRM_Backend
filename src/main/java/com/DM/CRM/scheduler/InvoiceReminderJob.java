package com.DM.CRM.scheduler;

import com.DM.CRM.service.ReminderService;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Daily 9:00 am: marks late invoices Overdue and sends due-soon and overdue reminders (days come from Settings).
 * Switch all jobs off with app.scheduler.enabled=false. Safe to run twice: the run key (see job_runs) lets a run happen once.
 */
@Component
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class InvoiceReminderJob implements ScheduledJob {

    private final JobExecutor executor;
    private final ReminderService reminderService;

    public InvoiceReminderJob(JobExecutor executor, ReminderService reminderService) {
        this.executor = executor;
        this.reminderService = reminderService;
    }

    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    public void scheduled() {
        executor.executeDaily(name(), 9, work());
    }

    @Override
    public String name() {
        return "InvoiceReminderJob";
    }

    @Override
    public void run(String runKey) {
        executor.executeForEachAgency(name(), runKey, work());
    }

    private JobWork work() {
        return () -> reminderService.sendInvoiceReminders();
    }
}
