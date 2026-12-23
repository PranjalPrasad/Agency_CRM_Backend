package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.requestDto.ExportRequestCreateRequest;
import com.DM.CRM.dto.responseDto.ExportDownloadResponse;
import com.DM.CRM.dto.responseDto.ExportRequestResponse;
import com.DM.CRM.dto.responseDto.ExportZipResult;
import com.DM.CRM.entity.Client;
import com.DM.CRM.entity.ExportRequest;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.ExportStatus;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ConflictException;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.exporter.ExportZipBuilder;
import com.DM.CRM.mapper.SettingsMapper;
import com.DM.CRM.provider.EmailProvider;
import com.DM.CRM.provider.FileStorageProvider;
import com.DM.CRM.provider.dto.EmailMessage;
import com.DM.CRM.repository.ClientRepository;
import com.DM.CRM.repository.ExportRequestRepository;
import com.DM.CRM.repository.UserRepository;
import com.DM.CRM.security.ClientAccessService;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ExportRequestService;
import com.DM.CRM.util.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Step 17: data export (Owner only).
 * The ZIP is built right away (a few MB at most for an agency of this size), stored in file storage under exports/,
 * and a link is emailed to the Owner. The link only opens the Settings screen; the file itself is sent by
 * GET /settings/export-requests/{id}/download, which needs the Owner's sign-in. Files expire after 7 days.
 * Every request and every download is written to the audit log (Data export).
 * A failed build is saved as FAILED with a short message (the details go to the server log).
 */
@Service
@Transactional
public class ExportRequestServiceImpl implements ExportRequestService {

    private static final Logger LOG = LoggerFactory.getLogger(ExportRequestServiceImpl.class);
    private static final int MAX_PER_DAY = 5;
    private static final int KEEP_DAYS = 7;
    private static final int LIST_SIZE = 20;

    private final CurrentUserService currentUserService;
    private final ClientAccessService clientAccessService;
    private final ClientRepository clientRepository;
    private final UserRepository userRepository;
    private final ExportRequestRepository exportRequestRepository;
    private final ExportZipBuilder zipBuilder;
    private final FileStorageProvider storage;
    private final EmailProvider emailProvider;
    private final SettingsMapper settingsMapper;
    private final AuditService auditService;
    private final String publicUrl;

    public ExportRequestServiceImpl(CurrentUserService currentUserService,
                                    ClientAccessService clientAccessService,
                                    ClientRepository clientRepository,
                                    UserRepository userRepository,
                                    ExportRequestRepository exportRequestRepository,
                                    ExportZipBuilder zipBuilder,
                                    FileStorageProvider storage,
                                    EmailProvider emailProvider,
                                    SettingsMapper settingsMapper,
                                    AuditService auditService,
                                    @Value("${app.public-url:http://localhost:5500}") String publicUrl) {
        this.currentUserService = currentUserService;
        this.clientAccessService = clientAccessService;
        this.clientRepository = clientRepository;
        this.userRepository = userRepository;
        this.exportRequestRepository = exportRequestRepository;
        this.zipBuilder = zipBuilder;
        this.storage = storage;
        this.emailProvider = emailProvider;
        this.settingsMapper = settingsMapper;
        this.auditService = auditService;
        this.publicUrl = publicUrl.endsWith("/") ? publicUrl.substring(0, publicUrl.length() - 1) : publicUrl;
    }

    @Override
    public ExportRequestResponse create(ExportRequestCreateRequest request) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        Long clientId = request == null ? null : request.clientId();
        Client client = null;
        if (clientId != null) {
            clientAccessService.assertCanAccess(clientId);
            client = clientRepository.findById(clientId).orElseThrow(() -> new NotFoundException("Client not found"));
        }
        Long userId = currentUserService.getUserId();
        Instant dayStart = DateTimeUtil.startOfDay(DateTimeUtil.today());
        if (exportRequestRepository.countByCreatedByAndCreatedAtGreaterThanEqual(userId, dayStart) >= MAX_PER_DAY) {
            throw new ConflictException("You can request at most " + MAX_PER_DAY + " exports a day. Try again tomorrow");
        }

        ExportRequest export = new ExportRequest();
        export.setClientId(clientId);
        export.setStatus(ExportStatus.PENDING);
        export = exportRequestRepository.save(export);

        String scope = client == null ? "All clients" : client.getName();
        try {
            ExportZipResult zip = zipBuilder.build(clientId, scope, DateTimeUtil.today().toString());
            String key = "exports/" + UUID.randomUUID() + ".zip";
            storage.save(key, new ByteArrayInputStream(zip.content()));

            export.setStatus(ExportStatus.READY);
            export.setFileKey(key);
            export.setFileName(fileName(scope));
            export.setFileSize((long) zip.content().length);
            export.setRowCount(zip.rowCount());
            export.setExpiresAt(Instant.now().plus(KEEP_DAYS, ChronoUnit.DAYS));
            exportRequestRepository.save(export);
            sendLink(userId, export);
            auditService.record(AuditCategory.DATA_EXPORT, clientId, export.getId(),
                    "Requested data export of " + scope + " (" + zip.rowCount() + " rows)");
        } catch (RuntimeException ex) {
            LOG.error("Data export {} failed", export.getId(), ex);
            export.setStatus(ExportStatus.FAILED);
            export.setErrorMessage("The export could not be built. Please try again or check the server log");
            exportRequestRepository.save(export);
            auditService.record(AuditCategory.DATA_EXPORT, clientId, export.getId(),
                    "Data export of " + scope + " failed");
        }
        return settingsMapper.toExportResponse(export);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExportRequestResponse> list() {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        return settingsMapper.toExportResponses(exportRequestRepository.findByCreatedByOrderByIdDesc(
                currentUserService.getUserId(), PageRequest.of(0, LIST_SIZE)));
    }

    @Override
    public ExportDownloadResponse download(Long id) {
        currentUserService.assertAnyRole(Role.AGENCY_ADMIN);
        ExportRequest export = exportRequestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Export not found"));
        if (!currentUserService.getUserId().equals(export.getCreatedBy())) {
            throw new NotFoundException("Export not found");
        }
        boolean timeOver = export.getExpiresAt() != null && export.getExpiresAt().isBefore(Instant.now());
        if (export.getStatus() == ExportStatus.READY && timeOver) {
            // Not changed here: a refused request rolls back. ExportCleanupJob (expireOld) deletes the file.
            throw new ConflictException("This export has expired. Request a new one");
        }
        if (export.getStatus() != ExportStatus.READY) {
            throw new ConflictException("This export is " + export.getStatus().getLabel().toLowerCase()
                    + ". Request a new one");
        }
        auditService.record(AuditCategory.DATA_EXPORT, export.getClientId(), export.getId(),
                "Downloaded data export #" + export.getId());
        return new ExportDownloadResponse(export.getFileName(), storage.load(export.getFileKey()));
    }

    @Override
    public int expireOld() {
        List<ExportRequest> old = exportRequestRepository.findByStatusAndExpiresAtBefore(ExportStatus.READY, Instant.now());
        for (ExportRequest export : old) {
            removeFile(export);
        }
        return old.size();
    }

    // ------------------------------------------------------------------ helpers

    private void removeFile(ExportRequest export) {
        if (export.getFileKey() != null) {
            storage.delete(export.getFileKey());
        }
        export.setStatus(ExportStatus.EXPIRED);
        export.setFileKey(null);
        exportRequestRepository.save(export);
    }

    /** A failed email never fails the export: the file is ready and shows in the list on the Settings screen. */
    private void sendLink(Long userId, ExportRequest export) {
        try {
            String email = userRepository.findById(userId).map(user -> user.getEmail()).orElse(null);
            if (email == null) {
                return;
            }
            String link = publicUrl + "/settings.html?export=" + export.getId();
            String body = "<p>Your data export is ready.</p><p><a href=\"" + link + "\">Open Settings to download it</a></p>"
                    + "<p>You need to sign in. The file is deleted after " + KEEP_DAYS + " days.</p>";
            emailProvider.send(new EmailMessage(email, "Your data export is ready", body));
        } catch (RuntimeException ex) {
            LOG.warn("Export {} is ready but the email could not be sent", export.getId(), ex);
        }
    }

    /** Example: Data-export-Sharma-Garments-2026-12-12.zip. Only letters, digits and dashes are kept. */
    private String fileName(String scope) {
        String clean = scope.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (clean.isEmpty()) {
            clean = "export";
        }
        if (clean.length() > 60) {
            clean = clean.substring(0, 60);
        }
        return "Data-export-" + clean + "-" + DateTimeUtil.today() + ".zip";
    }
}