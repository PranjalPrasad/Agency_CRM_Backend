package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.NotificationRequest;
import com.DM.CRM.dto.responseDto.LeadImportErrorResponse;
import com.DM.CRM.dto.responseDto.LeadImportResponse;
import com.DM.CRM.entity.Lead;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.LeadSource;
import com.DM.CRM.enums.NotificationType;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.LeadRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.LeadDraft;
import com.DM.CRM.service.LeadFactory;
import com.DM.CRM.service.LeadImportService;
import com.DM.CRM.service.NotificationService;
import com.DM.CRM.util.CsvUtil;
import com.DM.CRM.util.LeadFields;
import com.DM.CRM.util.LeadScoreCalculator;
import com.DM.CRM.util.PhoneUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Step 13: lead CSV import. Works with Meta's own export (UTF-16, tab separated) and with UTF-8 files that use
 * comma or semicolon. Limits: 5 MB and 5000 rows. A row is skipped when it has no usable phone or email (invalid),
 * or when the phone or Meta lead id already exists for the client or earlier in the same file (duplicate).
 * One cell cannot contain a line break. The whole import is one transaction, so a crash leaves nothing half done.
 */
@Service
@Transactional
public class LeadImportServiceImpl implements LeadImportService {

    private static final Role[] CAN_EDIT = {Role.AGENCY_ADMIN, Role.EXECUTIVE};
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_ROWS = 5000;
    private static final int MAX_ERRORS_SHOWN = 20;

    private final LeadRepository leadRepository;
    private final ClientRepository clientRepository;
    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final LeadFactory leadFactory;
    private final AuditService auditService;
    private final NotificationService notificationService;

    public LeadImportServiceImpl(LeadRepository leadRepository,
                                 ClientRepository clientRepository,
                                 CurrentUserService currentUserService,
                                 ClientAccessService clientAccessService,
                                 LeadFactory leadFactory,
                                 AuditService auditService,
                                 NotificationService notificationService) {
        this.leadRepository = leadRepository;
        this.clientRepository = clientRepository;
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.leadFactory = leadFactory;
        this.auditService = auditService;
        this.notificationService = notificationService;
    }

    @Override
    public LeadImportResponse importCsv(Long clientId, Long campaignId, Long ownerUserId, MultipartFile file) {
        currentUserService.assertAnyRole(CAN_EDIT);
        clientAccessService.assertCanAccess(clientId);

        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Choose a CSV file");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ValidationException("The file is larger than 5 MB");
        }
        leadFactory.checkCampaign(clientId, campaignId);
        Long ownerId = ownerUserId != null ? ownerUserId : defaultOwner(clientId);
        if (ownerId != null) {
            leadFactory.checkOwner(clientId, ownerId);
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("The file could not be read");
        }
        String[] lines = CsvUtil.decode(bytes).split("\\r?\\n", -1);
        int headerIndex = firstFilledLine(lines);
        if (headerIndex < 0) {
            throw new ValidationException("The file is empty");
        }
        char delimiter = CsvUtil.detectDelimiter(lines[headerIndex]);
        List<String> headers = new ArrayList<>();
        for (String cell : CsvUtil.splitLine(lines[headerIndex], delimiter)) {
            headers.add(LeadFields.normalizeKey(cell));
        }
        Map<String, String> probe = new LinkedHashMap<>();
        for (String header : headers) {
            probe.put(header, "x");
        }
        if (LeadFields.phone(probe) == null && LeadFields.email(probe) == null) {
            throw new ValidationException("The first line must name a phone or email column (for example phone_number or email)");
        }

        int total = 0;
        int imported = 0;
        int duplicates = 0;
        int invalid = 0;
        List<LeadImportErrorResponse> errors = new ArrayList<>();
        Set<String> seenPhones = new HashSet<>();
        Set<String> seenExternal = new HashSet<>();

        for (int i = headerIndex + 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            total++;
            if (total > MAX_ROWS) {
                throw new ValidationException("The file has more than " + MAX_ROWS + " rows. Split it into smaller files");
            }
            int lineNumber = i + 1;
            Map<String, String> row = new LinkedHashMap<>();
            List<String> cells = CsvUtil.splitLine(lines[i], delimiter);
            for (int c = 0; c < headers.size(); c++) {
                row.put(headers.get(c), c < cells.size() ? cells.get(c) : "");
            }
            Map<String, String> fields = LeadFields.normalizeKeys(row);

            String phone = PhoneUtil.normalize(LeadFields.phone(fields));
            String email = LeadFields.email(fields);
            if (email != null && !LeadScoreCalculator.isValidEmail(email)) {
                email = null;
            }
            if (phone != null && !PhoneUtil.isValidMobile(phone)) {
                if (email == null) {
                    invalid++;
                    addError(errors, lineNumber, "The phone is not a valid 10 digit mobile number");
                    continue;
                }
                phone = null;
            }
            if (phone == null && email == null) {
                invalid++;
                addError(errors, lineNumber, "No phone or email");
                continue;
            }
            String externalId = LeadFactory.cut(fields.get("id"), 80);
            boolean duplicate = (externalId != null
                    && (seenExternal.contains(externalId) || leadRepository.existsByClientIdAndExternalLeadId(clientId, externalId)))
                    || (phone != null && (seenPhones.contains(phone) || leadRepository.existsByClientIdAndPhone(clientId, phone)));
            if (duplicate) {
                duplicates++;
                continue;
            }
            if (externalId != null) {
                seenExternal.add(externalId);
            }
            if (phone != null) {
                seenPhones.add(phone);
            }
            Lead saved = leadFactory.create(new LeadDraft(clientId, campaignId, null, externalId, LeadFields.name(fields),
                    phone, email, LeadFields.city(fields), LeadSource.CSV_IMPORT, ownerId, parseTime(fields.get("created_time")),
                    LeadFields.extras(fields), false));
            if (saved.getId() != null) {
                imported++;
            }
        }

        auditService.record(AuditCategory.LEAD, clientId, null, "Imported " + imported + " leads from "
                + file.getOriginalFilename() + " (" + duplicates + " duplicates, " + invalid + " invalid)");
        if (imported > 0 && ownerId != null && !ownerId.equals(currentUserService.getUserId())) {
            notificationService.notifyUser(ownerId, clientId, new NotificationRequest(NotificationType.LEAD,
                    imported + " new leads imported", "A CSV file added " + imported + " leads for you", null,
                    "leads.html"));
        }
        return new LeadImportResponse(total, imported, duplicates, invalid, errors);
    }

    private static int firstFilledLine(String[] lines) {
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].isBlank()) {
                return i;
            }
        }
        return -1;
    }

    private static void addError(List<LeadImportErrorResponse> errors, int line, String reason) {
        if (errors.size() < MAX_ERRORS_SHOWN) {
            errors.add(new LeadImportErrorResponse(line, reason));
        }
    }

    /** Meta writes times like 2026-12-01T10:20:30+05:30. Anything else falls back to now. */
    private static Instant parseTime(String value) {
        if (value == null || value.isBlank()) {
            return Instant.now();
        }
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (DateTimeParseException ex) {
            try {
                return Instant.parse(value.trim());
            } catch (DateTimeParseException ex2) {
                return Instant.now();
            }
        }
    }

    private Long defaultOwner(Long clientId) {
        Long manager = leadFactory.managerOf(clientId);
        if (manager != null) {
            return manager;
        }
        return currentUserService.getRole().isStaff() ? currentUserService.getUserId() : null;
    }
}