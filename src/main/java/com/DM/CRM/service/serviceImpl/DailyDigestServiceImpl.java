package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.DashboardApprovalResponse;
import com.DM.CRM.dto.responseDto.DashboardSummaryResponse;
import com.DM.CRM.entity.User;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.scheduler.SystemRunner;
import com.DM.CRM.security.AuthUser;
import com.DM.CRM.service.DailyDigestService;
import com.DM.CRM.service.DashboardService;
import com.DM.CRM.util.IndianNumberFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Step 19: morning digest for Owners and Managers (needs the Dashboard of Step 16).
 * The Dashboard is read AS the person who gets the email (SystemRunner.runAs), so a Manager's email only holds
 * the clients assigned to that Manager. Client users never get this email.
 * One failing mailbox never stops the others. Names and titles are HTML-escaped, because people type them.
 */
@Service
public class DailyDigestServiceImpl implements DailyDigestService {

    private static final Logger LOG = LoggerFactory.getLogger(DailyDigestServiceImpl.class);
    private static final Role[] RECIPIENT_ROLES = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final int QUEUE_SHOWN = 5;

    private final UserRepository userRepository;
    private final DashboardService dashboardService;
    private final EmailProvider emailProvider;
    private final SystemRunner systemRunner;
    private final String publicUrl;

    public DailyDigestServiceImpl(UserRepository userRepository,
                                  DashboardService dashboardService,
                                  EmailProvider emailProvider,
                                  SystemRunner systemRunner,
                                  @Value("${app.public-url:http://localhost:5500}") String publicUrl) {
        this.userRepository = userRepository;
        this.dashboardService = dashboardService;
        this.emailProvider = emailProvider;
        this.systemRunner = systemRunner;
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    @Override
    public String sendDigests() {
        int sent = 0;
        int empty = 0;
        int failed = 0;
        for (Role role : RECIPIENT_ROLES) {
            for (User user : userRepository.search(null, role, EntityStatus.ACTIVE, PageRequest.of(0, 200)).getContent()) {
                try {
                    AuthUser identity = new AuthUser(user.getId(), user.getEmail(), user.getRole(), null);
                    DashboardSummaryResponse summary = systemRunner.runAs(identity, () -> dashboardService.summary(null));
                    String body = body(user, summary);
                    if (body == null) {
                        empty++;
                        continue;
                    }
                    emailProvider.send(new EmailMessage(user.getEmail(), "Your CRM summary for " + summary.today(), body));
                    sent++;
                } catch (RuntimeException ex) {
                    failed++;
                    LOG.warn("Digest for user {} failed: {}", user.getId(), ex.getMessage());
                }
            }
        }
        return "Sent " + sent + ", nothing to report " + empty + ", failed " + failed;
    }

    /** The email text, or null when there is nothing to tell this person. */
    private String body(User user, DashboardSummaryResponse s) {
        List<String> lines = new ArrayList<>();
        long approvals = s.creativesWaitingApproval() + s.campaignsWaitingApproval();
        if (approvals > 0) {
            lines.add(approvals + " item(s) waiting for client approval");
        }
        if (s.followUpsDue() > 0) {
            lines.add(s.followUpsDue() + " lead follow-up(s) due");
        }
        if (s.overdueInvoiceCount() > 0) {
            lines.add(s.overdueInvoiceCount() + " overdue invoice(s), Rs. " + IndianNumberFormat.money(s.overdueAmount()) + " unpaid");
        }
        if (s.overdueTasks() > 0) {
            lines.add(s.overdueTasks() + " task(s) overdue");
        }
        if (s.tasksDueToday() > 0) {
            lines.add(s.tasksDueToday() + " task(s) due today");
        }
        if (lines.isEmpty()) {
            return null;
        }
        StringBuilder html = new StringBuilder();
        html.append("<p>Good morning ").append(HtmlUtils.htmlEscape(firstName(user.getFullName()))).append(",</p>");
        html.append("<p>Here is what needs you today:</p><ul>");
        for (String line : lines) {
            html.append("<li>").append(HtmlUtils.htmlEscape(line)).append("</li>");
        }
        html.append("</ul>");
        List<DashboardApprovalResponse> queue = s.approvalQueue();
        if (!queue.isEmpty()) {
            html.append("<p>Waiting longest for approval:</p><ul>");
            for (int i = 0; i < Math.min(QUEUE_SHOWN, queue.size()); i++) {
                DashboardApprovalResponse item = queue.get(i);
                html.append("<li>").append(HtmlUtils.htmlEscape(item.title() == null ? "" : item.title()))
                        .append(" (").append(HtmlUtils.htmlEscape(item.clientName() == null ? "" : item.clientName()))
                        .append("), ").append(item.daysWaiting()).append(" day(s)</li>");
            }
            html.append("</ul>");
        }
        html.append("<p><a href=\"").append(publicUrl).append("/dashboard.html\">Open the Dashboard</a></p>");
        return html.toString();
    }

    private static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        return fullName.trim().split("\\s+")[0];
    }
}