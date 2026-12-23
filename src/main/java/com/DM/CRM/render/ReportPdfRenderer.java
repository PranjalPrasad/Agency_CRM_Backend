package com.DM.CRM.render;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.dto.responseDto.MetricsSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportCountResponse;
import com.DM.CRM.dto.responseDto.ReportDayRowResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportRowResponse;
import com.DM.CRM.util.IndianNumberFormat;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Report as a PDF with OpenPDF. A4 landscape (the tables have up to 10 columns).
 * The standard PDF fonts have no rupee sign, so amounts are written with "Rs." and Indian digit grouping.
 */
@Component
public class ReportPdfRenderer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final Color HEADER_BACKGROUND = new Color(235, 238, 243);
    private static final Color LINE = new Color(200, 205, 212);
    private static final Color MUTED = new Color(95, 105, 120);

    private final AgencyProfile agency;

    public ReportPdfRenderer(AgencyProfile agency) {
        this.agency = agency;
    }

    public byte[] render(ReportPerformanceResponse data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph(agency.name(), font(true, 16)));
            document.add(new Paragraph("Performance report: " + data.scopeLabel(), font(true, 11)));
            document.add(new Paragraph(DATE.format(data.from()) + " to " + DATE.format(data.to()), font(false, 9, MUTED)));
            document.add(new Paragraph(" ", font(false, 6)));

            addTable(document, "Summary", new String[]{"Spend (Rs.)", "Impressions", "Clicks", "Leads", "Conversions",
                    "CTR %", "CPC (Rs.)", "Cost per lead (Rs.)", "Conv. rate %"}, List.<String[]>of(summaryCells(data.totals())), false);
            addTable(document, "By client", rowHeads("Client"), rowCells(data.byClient()), true);
            addTable(document, "By campaign", rowHeads("Campaign"), rowCells(data.byCampaign()), true);
            addTable(document, "By platform", rowHeads("Platform"), rowCells(data.byPlatform()), true);
            addTable(document, "By day", new String[]{"Date", "Spend (Rs.)", "Impressions", "Reach", "Clicks", "Leads",
                    "Conversions", "CTR %", "Cost per lead (Rs.)"}, dayCells(data.byDay()), true);

            addTable(document, "Leads received in this period", new String[]{"Received", "Open", "Won", "Lost"},
                    List.<String[]>of(new String[]{count(data.leads().received()), count(data.leads().open()),
                            count(data.leads().won()), count(data.leads().lost())}), false);
            List<String[]> sources = new ArrayList<>();
            for (ReportCountResponse source : data.leads().bySource()) {
                sources.add(new String[]{source.label(), count(source.count())});
            }
            addTable(document, "Leads by source", new String[]{"Source", "Leads"}, sources, true);

            document.add(new Paragraph("Reach is shown for single days only, because the same person can be reached on "
                    + "several days. Numbers come from the daily campaign numbers saved in the CRM.", font(false, 8, MUTED)));
            document.close();
        } catch (DocumentException ex) {
            throw new IllegalStateException("The PDF could not be created", ex);
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------------ rows as text

    private static String[] rowHeads(String first) {
        return new String[]{first, "Spend (Rs.)", "Impressions", "Clicks", "Leads", "Conversions", "CTR %", "CPC (Rs.)",
                "Cost per lead (Rs.)", "Conv. rate %"};
    }

    private static String[] summaryCells(MetricsSummaryResponse t) {
        return new String[]{IndianNumberFormat.money(t.spend()), count(t.impressions()), count(t.clicks()), count(t.leads()),
                count(t.conversions()), t.ctr().toPlainString(), IndianNumberFormat.money(t.cpc()),
                IndianNumberFormat.money(t.costPerLead()), t.conversionRate().toPlainString()};
    }

    private static List<String[]> rowCells(List<ReportRowResponse> rows) {
        List<String[]> result = new ArrayList<>();
        for (ReportRowResponse row : rows) {
            result.add(new String[]{row.name() == null ? "" : row.name(), IndianNumberFormat.money(row.spend()),
                    count(row.impressions()), count(row.clicks()), count(row.leads()), count(row.conversions()),
                    row.ctr().toPlainString(), IndianNumberFormat.money(row.cpc()),
                    IndianNumberFormat.money(row.costPerLead()), row.conversionRate().toPlainString()});
        }
        return result;
    }

    private static List<String[]> dayCells(List<ReportDayRowResponse> days) {
        List<String[]> result = new ArrayList<>();
        for (ReportDayRowResponse day : days) {
            result.add(new String[]{DATE.format(day.date()), IndianNumberFormat.money(day.spend()), count(day.impressions()),
                    count(day.reach()), count(day.clicks()), count(day.leads()), count(day.conversions()),
                    day.ctr().toPlainString(), IndianNumberFormat.money(day.costPerLead())});
        }
        return result;
    }

    private static String count(long value) {
        return String.format(Locale.ENGLISH, "%,d", value);
    }

    // ------------------------------------------------------------------ table and fonts

    /** Skips a table with no rows. firstColumnLeft = true when the first column is a name or a date. */
    private void addTable(Document document, String title, String[] heads, List<String[]> rows, boolean firstColumnLeft)
            throws DocumentException {
        if (rows.isEmpty()) {
            return;
        }
        document.add(new Paragraph(title, font(true, 10)));
        PdfPTable table = new PdfPTable(heads.length);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        table.setSpacingBefore(4f);
        table.setSpacingAfter(10f);
        float[] widths = new float[heads.length];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = (i == 0 && firstColumnLeft) ? 3f : 2f;
        }
        table.setWidths(widths);
        for (int i = 0; i < heads.length; i++) {
            PdfPCell head = cell(heads[i], font(true, 7), i == 0 && firstColumnLeft ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT);
            head.setBackgroundColor(HEADER_BACKGROUND);
            table.addCell(head);
        }
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                table.addCell(cell(row[i], font(false, 7), i == 0 && firstColumnLeft ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT));
            }
        }
        document.add(table);
    }

    private static PdfPCell cell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text == null ? "" : text, font));
        cell.setHorizontalAlignment(align);
        cell.setPadding(3f);
        cell.setBorderColor(LINE);
        return cell;
    }

    private static Font font(boolean bold, float size) {
        return FontFactory.getFont(bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, size, Color.BLACK);
    }

    private static Font font(boolean bold, float size, Color color) {
        return FontFactory.getFont(bold ? FontFactory.HELVETICA_BOLD : FontFactory.HELVETICA, size, color);
    }
}