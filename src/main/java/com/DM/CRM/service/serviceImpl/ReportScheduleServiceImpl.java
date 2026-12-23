package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ReportScheduleRequest;
import com.DM.CRM.dto.responseDto.ReportScheduleResponse;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.ReportSchedule;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.ReportFrequency;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ReportMapper;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.ReportScheduleRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ReportScheduleService;
import com.DM.CRM.util.DateTimeUtil;
import com.DM.CRM.util.ReportScheduleDates;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Step 16: saved reports that are emailed on a schedule.
 * Only the Owner and the Manager can see, create or delete them, and only for clients they may open.
 * Nothing is sent here. ScheduledReportJob (Step 18) sends the report on nextRunOn and moves the date forward.
 */
@Service
@Transactional
public class ReportScheduleServiceImpl implements ReportScheduleService {

    private static final Role[] CAN_MANAGE = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final int MAX_SCHEDULES_PER_CLIENT = 10;
    private static final int MAX_RECIPIENTS = 5;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s,;]+@[^@\\s,;]+\\.[^@\\s,;]+$");

    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientScopeResolver clientScopeResolver;
    private final ClientRepository clientRepository;
    private final ReportScheduleRepository scheduleRepository;
    private final ReportMapper reportMapper;
    private final AuditService auditService;

    public ReportScheduleServiceImpl(CurrentUserService currentUserService,
                                     ClientAccessService clientAccessService,
                                     ClientScopeResolver clientScopeResolver,
                                     ClientRepository clientRepository,
                                     ReportScheduleRepository scheduleRepository,
                                     ReportMapper reportMapper,
                                     AuditService auditService) {
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientScopeResolver = clientScopeResolver;
        this.clientRepository = clientRepository;
        this.scheduleRepository = scheduleRepository;
        this.reportMapper = reportMapper;
        this.auditService = auditService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportScheduleResponse> list(Long clientId) {
        currentUserService.assertAnyRole(CAN_MANAGE);
        ClientScope scope = clientScopeResolver.resolve(clientId);
        return reportMapper.toScheduleResponses(scheduleRepository.findInScope(scope.allClients(), scope.ids()));
    }

    @Override
    public ReportScheduleResponse create(ReportScheduleRequest request) {
        currentUserService.assertAnyRole(CAN_MANAGE);
        clientAccessService.assertCanAccess(request.clientId());

        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new NotFoundException("Client not found"));
        if (request.frequency() == ReportFrequency.WEEKLY && request.dayOfWeek() == null) {
            throw new ValidationException("Choose the day of the week for a weekly report");
        }
        if (request.frequency() == ReportFrequency.MONTHLY && request.dayOfMonth() == null) {
            throw new ValidationException("Choose the day of the month (1 to 28) for a monthly report");
        }
        if (scheduleRepository.countByClientId(client.getId()) >= MAX_SCHEDULES_PER_CLIENT) {
            throw new ConflictException("A client can have at most " + MAX_SCHEDULES_PER_CLIENT + " scheduled reports");
        }

        Integer dayOfWeek = request.frequency() == ReportFrequency.WEEKLY ? request.dayOfWeek() : null;
        Integer dayOfMonth = request.frequency() == ReportFrequency.MONTHLY ? request.dayOfMonth() : null;

        ReportSchedule schedule = new ReportSchedule();
        schedule.setClientId(client.getId());
        schedule.setName(request.name().trim());
        schedule.setFrequency(request.frequency());
        schedule.setDayOfWeek(dayOfWeek);
        schedule.setDayOfMonth(dayOfMonth);
        schedule.setRange(request.range());
        schedule.setFormat(request.format());
        schedule.setRecipients(cleanRecipients(request.recipients()));
        schedule.setActive(true);
        schedule.setNextRunOn(ReportScheduleDates.next(request.frequency(), dayOfWeek, dayOfMonth, DateTimeUtil.today()));
        ReportSchedule saved = scheduleRepository.save(schedule);

        auditService.record(AuditCategory.SETTINGS, saved.getClientId(), saved.getId(),
                "Scheduled report \"" + saved.getName() + "\" (" + saved.getFrequency().getLabel() + ", "
                        + saved.getFormat().getLabel() + ") for " + client.getName() + ", first run " + saved.getNextRunOn());
        return reportMapper.toScheduleResponse(saved);
    }

    @Override
    public void delete(Long id) {
        currentUserService.assertAnyRole(CAN_MANAGE);
        ReportSchedule schedule = scheduleRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Scheduled report not found"));
        clientAccessService.assertCanAccess(schedule.getClientId());

        scheduleRepository.delete(schedule);
        auditService.record(AuditCategory.SETTINGS, schedule.getClientId(), schedule.getId(),
                "Deleted scheduled report \"" + schedule.getName() + "\"");
    }

    /** Splits on comma, semicolon or space, checks every address, removes repeats, and keeps at most 5. */
    private String cleanRecipients(String text) {
        Set<String> emails = new LinkedHashSet<>();
        for (String part : text.split("[,;\\s]+")) {
            String email = part.trim().toLowerCase(Locale.ROOT);
            if (email.isEmpty()) {
                continue;
            }
            if (!EMAIL.matcher(email).matches()) {
                throw new ValidationException("'" + part.trim() + "' is not a valid email address");
            }
            emails.add(email);
        }
        if (emails.isEmpty()) {
            throw new ValidationException("Add at least one email address");
        }
        if (emails.size() > MAX_RECIPIENTS) {
            throw new ValidationException("Add at most " + MAX_RECIPIENTS + " email addresses");
        }
        String joined = String.join(",", emails);
        if (joined.length() > 500) {
            throw new ValidationException("The email list is too long");
        }
        return joined;
    }
}