package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.LeadExportResponse;
import com.DM.CRM.dto.responseDto.LeadResponse;
import com.DM.CRM.entity.Lead;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.LeadSource;
import com.DM.CRM.enums.Role;
import com.DM.CRM.mapper.LeadMapper;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.security.ClientScope;
import com.DM.CRM.security.ClientScopeResolver;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.LeadExportService;
import com.DM.CRM.util.CsvUtil;
import com.DM.CRM.util.DateTimeUtil;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Step 13: CSV export. Only agency staff who can edit leads, only the clients they may open, at most 10000 rows,
 * test leads left out. The file starts with a UTF-8 marker so Excel shows Hindi and other scripts correctly.
 * Every cell goes through CsvUtil.escape, which also blocks spreadsheet formula injection.
 * Every export writes an audit line.
 */
@Service
@Transactional(readOnly = true)
public class LeadExportServiceImpl implements LeadExportService {

    private static final Role[] CAN_EXPORT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final int MAX_ROWS = 10000;
    private static final String HEADER = "Name,Phone,Email,City,Client,Campaign,Stage,Owner,Source,Score,"
            + "Next follow-up,Received at,Notes";

    private final LeadRepository leadRepository;
    private final LeadMapper leadMapper;
    private final ClientScopeResolver clientScopeResolver;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;

    public LeadExportServiceImpl(LeadRepository leadRepository,
                                 LeadMapper leadMapper,
                                 ClientScopeResolver clientScopeResolver,
                                 CurrentUserService currentUserService,
                                 AuditService auditService) {
        this.leadRepository = leadRepository;
        this.leadMapper = leadMapper;
        this.clientScopeResolver = clientScopeResolver;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
    }

    @Override
    public LeadExportResponse export(Long clientId, Long campaignId, Long stageId, Long ownerUserId, LeadSource source,
                                     boolean dueOnly, String q) {
        currentUserService.assertAnyRole(CAN_EXPORT);

        ClientScope scope = clientScopeResolver.resolve(clientId);
        Page<Lead> page = leadRepository.search(scope.allClients(), scope.ids(), false, campaignId, stageId, ownerUserId,
                source, dueOnly, DateTimeUtil.today(), (q == null || q.isBlank()) ? null : q.trim(),
                PageRequest.of(0, MAX_ROWS, Sort.by("id").descending()));
        List<LeadResponse> leads = leadMapper.toResponses(page.getContent());

        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (LeadResponse lead : leads) {
            lines.add(String.join(",",
                    CsvUtil.escape(lead.name()),
                    CsvUtil.escape(lead.phone()),
                    CsvUtil.escape(lead.email()),
                    CsvUtil.escape(lead.city()),
                    CsvUtil.escape(lead.clientName()),
                    CsvUtil.escape(lead.campaignName()),
                    CsvUtil.escape(lead.stageName()),
                    CsvUtil.escape(lead.ownerName()),
                    CsvUtil.escape(lead.sourceLabel()),
                    String.valueOf(lead.score()),
                    lead.nextFollowUpDate() == null ? "" : lead.nextFollowUpDate().toString(),
                    lead.receivedAt() == null ? "" : lead.receivedAt().toString(),
                    CsvUtil.escape(lead.notes())));
        }
        String text = "\uFEFF" + String.join("\r\n", lines) + "\r\n";
        auditService.record(AuditCategory.DATA_EXPORT, clientId, null, "Exported " + leads.size() + " leads to CSV");
        return new LeadExportResponse(text.getBytes(StandardCharsets.UTF_8), "leads-" + DateTimeUtil.today() + ".csv");
    }
}