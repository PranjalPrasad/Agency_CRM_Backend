package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.entity.Invoice;
import com.DM.CRM.entity.Lead;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.SettingSection;
import com.DM.CRM.repository.JobQueryRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.service.InvoiceService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.service.ReminderService;
import com.DM.CRM.service.SettingsReader;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.IndianNumberFormat;
import com.DM.CRM.util.MoneyUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 19: invoice and lead reminders. No sign-in needed (system work).
 * Days come from the Invoicing settings (Step 17): remindBeforeDays and overdueEveryDays.
 * Safe to run twice on one day only because JobExecutor lets a given day run once. The messages themselves are not tracked.
 * Reminders stop 60 days after the due date: after that the agency should call the client, not send another notification.
 */
@Service
@Transactional
public class ReminderServiceImpl implements ReminderService {

    private static final int STOP_AFTER_OVERDUE_DAYS = 60;
    private static final int NAMES_SHOWN = 3;

    private final InvoiceService invoiceService;
    private final JobQueryRepository jobQueryRepository;
    private final LeadRepository leadRepository;
    private final NotificationService notificationService;
    private final SettingsReader settingsReader;

    public ReminderServiceImpl(InvoiceService invoiceService,
                               JobQueryRepository jobQueryRepository,
                               LeadRepository leadRepository,
                               NotificationService notificationService,
                               SettingsReader settingsReader) {
        this.invoiceService = invoiceService;
        this.jobQueryRepository = jobQueryRepository;
        this.leadRepository = leadRepository;
        this.notificationService = notificationService;
        this.settingsReader = settingsReader;
    }

    @Override
    public String sendInvoiceReminders() {
        int markedOverdue = invoiceService.markOverdue();

        int remindBefore = settingsReader.getInt(SettingSection.INVOICING, "remindBeforeDays");
        int overdueEvery = Math.max(1, settingsReader.getInt(SettingSection.INVOICING, "overdueEveryDays"));
        LocalDate today = DateTimeUtil.today();

        int dueSoon = 0;
        int overdue = 0;
        for (Invoice invoice : jobQueryRepository.findOpenInvoicesDueBy(today.plusDays(remindBefore))) {
            BigDecimal balance = MoneyUtil.nz(invoice.getNetPayable()).subtract(MoneyUtil.nz(invoice.getPaidAmount()));
            if (balance.signum() <= 0) {
                continue;
            }
            long daysLeft = DateTimeUtil.daysBetween(today, invoice.getDueDate());
            if (daysLeft >= 0) {
                if (daysLeft == remindBefore) {
                    send(invoice, NotificationType.DUE, "Invoice due " + (daysLeft == 0 ? "today" : "in " + daysLeft + " days"),
                            "Invoice " + invoice.getNumber() + ": Rs. " + IndianNumberFormat.money(balance)
                                    + " is due on " + invoice.getDueDate() + ".");
                    dueSoon++;
                }
                continue;
            }
            long daysLate = -daysLeft;
            if (daysLate <= STOP_AFTER_OVERDUE_DAYS && daysLate % overdueEvery == 0) {
                send(invoice, NotificationType.OVERDUE, "Invoice overdue by " + daysLate + " days",
                        "Invoice " + invoice.getNumber() + ": Rs. " + IndianNumberFormat.money(balance)
                                + " was due on " + invoice.getDueDate() + " and is still unpaid.");
                overdue++;
            }
        }
        return "Marked overdue " + markedOverdue + ", due-soon reminders " + dueSoon + ", overdue reminders " + overdue;
    }

    @Override
    public String sendLeadFollowUps() {
        LocalDate today = DateTimeUtil.today();
        Map<Long, List<Lead>> byOwner = new LinkedHashMap<>();
        Map<Long, List<Lead>> noOwnerByClient = new LinkedHashMap<>();
        int total = 0;
        for (Lead lead : leadRepository.findDueFollowUps(today)) {
            total++;
            if (lead.getOwnerUserId() != null) {
                byOwner.computeIfAbsent(lead.getOwnerUserId(), key -> new ArrayList<>()).add(lead);
            } else {
                noOwnerByClient.computeIfAbsent(lead.getClientId(), key -> new ArrayList<>()).add(lead);
            }
        }
        for (Map.Entry<Long, List<Lead>> entry : byOwner.entrySet()) {
            List<Lead> leads = entry.getValue();
            Long clientId = singleClient(leads);
            notificationService.notifyUser(entry.getKey(), clientId, followUpNotice(leads));
        }
        for (Map.Entry<Long, List<Lead>> entry : noOwnerByClient.entrySet()) {
            notificationService.notifyAgencyTeam(entry.getKey(), followUpNotice(entry.getValue()));
        }
        return "Leads due " + total + ", owners told " + byOwner.size() + ", clients without owner " + noOwnerByClient.size();
    }

    // ------------------------------------------------------------------ helpers

    private void send(Invoice invoice, NotificationType type, String title, String message) {
        NotificationRequest request = new NotificationRequest(type, title, message, invoice.getId(),
                "invoices.html?id=" + invoice.getId());
        notificationService.notifyClient(invoice.getClientId(), request);
        notificationService.notifyAgencyTeam(invoice.getClientId(), request);
    }

    private NotificationRequest followUpNotice(List<Lead> leads) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < Math.min(NAMES_SHOWN, leads.size()); i++) {
            names.add(shortName(leads.get(i).getName()));
        }
        String more = leads.size() > NAMES_SHOWN ? " and " + (leads.size() - NAMES_SHOWN) + " more" : "";
        String title = leads.size() == 1 ? "1 lead follow-up is due" : leads.size() + " lead follow-ups are due";
        return new NotificationRequest(NotificationType.LEAD, title, "Follow up today: " + String.join(", ", names) + more + ".",
                null, "leads.html?due=1");
    }

    /** The client id when every lead belongs to one client, otherwise null (a general notification). */
    private Long singleClient(List<Lead> leads) {
        Long first = leads.get(0).getClientId();
        for (Lead lead : leads) {
            if (!first.equals(lead.getClientId())) {
                return null;
            }
        }
        return first;
    }

    private static String shortName(String name) {
        String clean = name == null ? "" : name.replaceAll("[\\p{Cntrl}]+", " ").trim();
        return clean.length() > 30 ? clean.substring(0, 30) : clean;
    }
}
