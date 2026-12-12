package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.MetricsSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportRowResponse;
import com.DM.CRM.entity.ReportSchedule;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import com.DM.CRM.repository.ReportScheduleRepository;
import com.DM.CRM.scheduler.SystemRunner;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.service.ReportService;
import com.DM.CRM.service.ScheduledReportRunService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.IndianNumberFormat;
import com.DM.CRM.util.ReportScheduleDates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Step 19: sends the saved reports of Step 16 whose nextRunOn has come.
 * The report is read as the built-in system Owner (all clients allowed), for ONE client, the one of the schedule.
 * The email shows the numbers as a table, because EmailMessage cannot carry attachments yet.
 * nextRunOn moves forward only if at least one address got the email. If every address failed, the schedule stays due
 * and is tried again on the next run, so a report is never silently lost.
 */
@Service
public class ScheduledReportRunServiceImpl implements ScheduledReportRunService {

    private static final Logger LOG = LoggerFactory.getLogger(ScheduledReportRunServiceImpl.class);
    private static final int CAMPAIGNS_SHOWN = 5;

    private final ReportScheduleRepository scheduleRepository;
    private final ReportService reportService;
    private final EmailProvider emailProvider;
    private final NotificationService notificationService;
    private final SystemRunner systemRunner;
    private final String publicUrl;

    public ScheduledReportRunServiceImpl(ReportScheduleRepository scheduleRepository,
                                         ReportService reportService,
                                         EmailProvider emailProvider,
                                         NotificationService notificationService,
                                         SystemRunner systemRunner,
                                         @Value("${app.public-url:http://localhost:5500}") String publicUrl) {
        this.scheduleRepository = scheduleRepository;
        this.reportService = reportService;
        this.emailProvider = emailProvider;
        this.notificationService = notificationService;
        this.systemRunner = systemRunner;
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    @Override
    public String runDue() {
        LocalDate today = DateTimeUtil.today();
        int sent = 0;
        int failed = 0;
        for (ReportSchedule schedule : scheduleRepository.findByActiveTrueAndNextRunOnLessThanEqual(today)) {
            try {
                ReportPerformanceResponse data = systemRunner.runAsSystem(() -> reportService.performance(
                        schedule.getClientId(), null, schedule.getRange().from(today), schedule.getRange().to(today)));
                String subject = schedule.getName() + ": " + data.scopeLabel() + ", " + data.from() + " to " + data.to();
                String html = html(schedule, data);

                int delivered = 0;
                for (String address : schedule.getRecipients().split(",")) {
                    try {
                        emailProvider.send(new EmailMessage(address.trim(), subject, html));
                        delivered++;
                    } catch (RuntimeException ex) {
                        LOG.warn("Report email to one address of schedule {} failed: {}", schedule.getId(), ex.getMessage());
                    }
                }
                if (delivered == 0) {
                    failed++;
                    continue;
                }
                schedule.setLastRunAt(Instant.now());
                schedule.setNextRunOn(ReportScheduleDates.next(schedule.getFrequency(), schedule.getDayOfWeek(),
                        schedule.getDayOfMonth(), today));
                scheduleRepository.save(schedule);
                notificationService.notifyAgencyTeam(schedule.getClientId(), new NotificationRequest(NotificationType.REPORT,
                        "Scheduled report sent", schedule.getName() + " was emailed to " + delivered + " address(es).",
                        schedule.getId(), "reports.html"));
                sent++;
            } catch (RuntimeException ex) {
                failed++;
                LOG.warn("Scheduled report {} failed: {}", schedule.getId(), ex.getMessage());
            }
        }
        return "Reports sent " + sent + ", failed " + failed;
    }

    private String html(ReportSchedule schedule, ReportPerformanceResponse data) {
        MetricsSummaryResponse t = data.totals();
        StringBuilder out = new StringBuilder();
        out.append("<p><b>").append(esc(schedule.getName())).append("</b><br>")
                .append(esc(data.scopeLabel())).append(", ").append(data.from()).append(" to ").append(data.to()).append("</p>");
        out.append("<table cellpadding=\"6\" style=\"border-collapse:collapse\">");
        row(out, "Spend", "Rs. " + IndianNumberFormat.money(t.spend()));
        row(out, "Impressions", count(t.impressions()));
        row(out, "Clicks", count(t.clicks()));
        row(out, "Leads", count(t.leads()));
        row(out, "Cost per lead", "Rs. " + IndianNumberFormat.money(t.costPerLead()));
        row(out, "CTR", t.ctr() + "%");
        out.append("</table>");
        List<ReportRowResponse> campaigns = data.byCampaign();
        if (!campaigns.isEmpty()) {
            out.append("<p>Biggest campaigns:</p><ul>");
            for (int i = 0; i < Math.min(CAMPAIGNS_SHOWN, campaigns.size()); i++) {
                ReportRowResponse c = campaigns.get(i);
                out.append("<li>").append(esc(c.name())).append(": Rs. ").append(IndianNumberFormat.money(c.spend()))
                        .append(", ").append(count(c.leads())).append(" leads</li>");
            }
            out.append("</ul>");
        }
        out.append("<p>Full report with all tables: <a href=\"").append(publicUrl).append("/reports.html\">open Reports</a></p>");
        return out.toString();
    }

    private static void row(StringBuilder out, String label, String value) {
        out.append("<tr><td style=\"border:1px solid #ccc\">").append(label).append("</td><td style=\"border:1px solid #ccc\">")
                .append(esc(value)).append("</td></tr>");
    }

    private static String esc(String text) {
        return HtmlUtils.htmlEscape(text == null ? "" : text);
    }

    private static String count(long value) {
        return String.format(Locale.ENGLISH, "%,d", value);
    }
}
