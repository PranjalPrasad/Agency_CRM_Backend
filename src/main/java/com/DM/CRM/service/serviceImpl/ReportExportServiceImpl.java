package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.dto.responseDto.ExportJobResponse;
import com.DM.CRM.dto.responseDto.ReportFileResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.entity.ExportJob;
import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.enums.ReportFormat;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.ValidationException;
import com.DM.CRM.mapper.ReportMapper;
import com.DM.CRM.render.ReportCsvRenderer;
import com.DM.CRM.render.ReportPdfRenderer;
import com.DM.CRM.render.ReportXlsxRenderer;
import com.DM.CRM.repository.ExportJobRepository;
import com.DM.CRM.security.CurrentUserService;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.ReportExportService;
import com.DM.CRM.service.ReportService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * Step 16: report download as PDF, CSV or Excel.
 * The numbers come from ReportService.performance, so the role check and the client scope are exactly the same as on screen.
 * Every download is saved in export_jobs and in the audit log (Data export), because it takes client data out of the CRM.
 */
@Service
@Transactional
public class ReportExportServiceImpl implements ReportExportService {

    private static final Role[] CAN_EXPORT = {Role.AGENCY_ADMIN, Role.EXECUTIVE, Role.CLIENT_ADMIN, Role.CLIENT_VIEWER};
    private static final String REPORT_TYPE = "PERFORMANCE";
    private static final int RECENT = 20;

    private final CurrentUserService currentUserService;
    private final ReportService reportService;
    private final ReportCsvRenderer csvRenderer;
    private final ReportXlsxRenderer xlsxRenderer;
    private final ReportPdfRenderer pdfRenderer;
    private final ExportJobRepository exportJobRepository;
    private final ReportMapper reportMapper;
    private final AuditService auditService;

    public ReportExportServiceImpl(CurrentUserService currentUserService,
                                   ReportService reportService,
                                   ReportCsvRenderer csvRenderer,
                                   ReportXlsxRenderer xlsxRenderer,
                                   ReportPdfRenderer pdfRenderer,
                                   ExportJobRepository exportJobRepository,
                                   ReportMapper reportMapper,
                                   AuditService auditService) {
        this.currentUserService = currentUserService;
        this.reportService = reportService;
        this.csvRenderer = csvRenderer;
        this.xlsxRenderer = xlsxRenderer;
        this.pdfRenderer = pdfRenderer;
        this.exportJobRepository = exportJobRepository;
        this.reportMapper = reportMapper;
        this.auditService = auditService;
    }

    @Override
    public ReportFileResponse export(Long clientId, Long campaignId, LocalDate from, LocalDate to, String formatText) {
        currentUserService.assertAnyRole(CAN_EXPORT);
        ReportFormat format = parseFormat(formatText);
        ReportPerformanceResponse data = reportService.performance(clientId, campaignId, from, to);

        byte[] content = switch (format) {
            case PDF -> pdfRenderer.render(data);
            case CSV -> csvRenderer.render(data);
            case XLSX -> xlsxRenderer.render(data);
        };
        String fileName = fileName(data, format);

        ExportJob job = new ExportJob();
        job.setClientId(data.clientId());
        job.setCampaignId(data.campaignId());
        job.setReportType(REPORT_TYPE);
        job.setFormat(format);
        job.setPeriodFrom(data.from());
        job.setPeriodTo(data.to());
        job.setFileName(fileName);
        job.setFileSize(content.length);
        job.setRowCount(data.byClient().size() + data.byCampaign().size() + data.byPlatform().size() + data.byDay().size());
        ExportJob saved = exportJobRepository.save(job);

        auditService.record(AuditCategory.DATA_EXPORT, data.clientId(), saved.getId(),
                "Downloaded performance report (" + format.getLabel() + ") for " + data.scopeLabel()
                        + ", " + data.from() + " to " + data.to());
        return new ReportFileResponse(fileName, format.getContentType(), content);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExportJobResponse> recent() {
        currentUserService.assertAnyRole(CAN_EXPORT);
        return reportMapper.toExportResponses(
                exportJobRepository.findByCreatedByOrderByIdDesc(currentUserService.getUserId(), PageRequest.of(0, RECENT)));
    }

    private ReportFormat parseFormat(String text) {
        try {
            return ReportFormat.fromLabel(text);
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Format must be pdf, csv or xlsx");
        }
    }

    /** Example: Report-Sharma-Garments-2026-11-01-to-2026-11-30.pdf. Only letters, digits and dashes are kept. */
    private String fileName(ReportPerformanceResponse data, ReportFormat format) {
        String scope = data.scopeLabel().replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (scope.isEmpty()) {
            scope = "report";
        }
        if (scope.length() > 60) {
            scope = scope.substring(0, 60);
        }
        return "Report-" + scope + "-" + data.from() + "-to-" + data.to() + "." + format.getExtension().toLowerCase(Locale.ROOT);
    }
}