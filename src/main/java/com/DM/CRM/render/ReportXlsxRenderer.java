package com.DM.CRM.render;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.dto.responseDto.MetricsSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportCountResponse;
import com.DM.CRM.dto.responseDto.ReportDayRowResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportRowResponse;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Report as an Excel (.xlsx) workbook: Summary, By client, By campaign, By platform, By day.
 * Numbers are real numbers (not text), so the agency can sort and add them. Text is always stored as text,
 * never as a formula, so a client or campaign name that starts with "=" cannot run anything.
 */
@Component
public class ReportXlsxRenderer {

    private static final String[] ROW_HEADS = {"Spend (Rs.)", "Impressions", "Clicks", "Leads", "Conversions",
            "CTR %", "CPC (Rs.)", "Cost per lead (Rs.)", "Conversion rate %"};

    private final AgencyProfile agency;

    public ReportXlsxRenderer(AgencyProfile agency) {
        this.agency = agency;
    }

    public byte[] render(ReportPerformanceResponse data) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XlsxStyles styles = styles(workbook);
            summarySheet(workbook, data, styles);
            rowSheet(workbook, "By client", "Client", data.byClient(), styles);
            rowSheet(workbook, "By campaign", "Campaign", data.byCampaign(), styles);
            rowSheet(workbook, "By platform", "Platform", data.byPlatform(), styles);
            daySheet(workbook, data.byDay(), styles);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("The Excel file could not be created", ex);
        }
    }

    // ------------------------------------------------------------------ sheets

    private void summarySheet(XSSFWorkbook workbook, ReportPerformanceResponse data, XlsxStyles styles) {
        Sheet sheet = workbook.createSheet("Summary");
        int r = 0;
        text(sheet.createRow(r++), 0, agency.name() + " performance report", styles.title());
        text(sheet.createRow(r), 0, "Scope", styles.head());
        text(sheet.getRow(r++), 1, data.scopeLabel(), null);
        text(sheet.createRow(r), 0, "Period", styles.head());
        text(sheet.getRow(r++), 1, data.from() + " to " + data.to(), null);
        r++;

        headRow(sheet.createRow(r++), styles, ROW_HEADS);
        MetricsSummaryResponse t = data.totals();
        Row totals = sheet.createRow(r++);
        number(totals, 0, t.spend(), styles.money());
        number(totals, 1, t.impressions(), styles.whole());
        number(totals, 2, t.clicks(), styles.whole());
        number(totals, 3, t.leads(), styles.whole());
        number(totals, 4, t.conversions(), styles.whole());
        number(totals, 5, t.ctr(), styles.percent());
        number(totals, 6, t.cpc(), styles.money());
        number(totals, 7, t.costPerLead(), styles.money());
        number(totals, 8, t.conversionRate(), styles.percent());
        r++;

        text(sheet.createRow(r++), 0, "Leads received in this period", styles.title());
        headRow(sheet.createRow(r++), styles, "Received", "Open", "Won", "Lost");
        Row leads = sheet.createRow(r++);
        number(leads, 0, data.leads().received(), styles.whole());
        number(leads, 1, data.leads().open(), styles.whole());
        number(leads, 2, data.leads().won(), styles.whole());
        number(leads, 3, data.leads().lost(), styles.whole());
        List<ReportCountResponse> sources = data.leads().bySource();
        if (!sources.isEmpty()) {
            r++;
            headRow(sheet.createRow(r++), styles, "Lead source", "Leads");
            for (ReportCountResponse source : sources) {
                Row row = sheet.createRow(r++);
                text(row, 0, source.label(), null);
                number(row, 1, source.count(), styles.whole());
            }
        }
        for (int i = 0; i < ROW_HEADS.length; i++) {
            sheet.setColumnWidth(i, 16 * 256);
        }
        sheet.setColumnWidth(0, 28 * 256);
    }

    private void rowSheet(XSSFWorkbook workbook, String sheetName, String firstHead, List<ReportRowResponse> rows,
                          XlsxStyles styles) {
        if (rows.isEmpty()) {
            return;
        }
        Sheet sheet = workbook.createSheet(sheetName);
        String[] heads = new String[ROW_HEADS.length + 1];
        heads[0] = firstHead;
        System.arraycopy(ROW_HEADS, 0, heads, 1, ROW_HEADS.length);
        headRow(sheet.createRow(0), styles, heads);
        int r = 1;
        for (ReportRowResponse item : rows) {
            Row row = sheet.createRow(r++);
            text(row, 0, item.name() == null ? "" : item.name(), null);
            number(row, 1, item.spend(), styles.money());
            number(row, 2, item.impressions(), styles.whole());
            number(row, 3, item.clicks(), styles.whole());
            number(row, 4, item.leads(), styles.whole());
            number(row, 5, item.conversions(), styles.whole());
            number(row, 6, item.ctr(), styles.percent());
            number(row, 7, item.cpc(), styles.money());
            number(row, 8, item.costPerLead(), styles.money());
            number(row, 9, item.conversionRate(), styles.percent());
        }
        sheet.createFreezePane(1, 1);
        sheet.setColumnWidth(0, 32 * 256);
        for (int i = 1; i < heads.length; i++) {
            sheet.setColumnWidth(i, 16 * 256);
        }
    }

    private void daySheet(XSSFWorkbook workbook, List<ReportDayRowResponse> days, XlsxStyles styles) {
        if (days.isEmpty()) {
            return;
        }
        Sheet sheet = workbook.createSheet("By day");
        headRow(sheet.createRow(0), styles, "Date", "Spend (Rs.)", "Impressions", "Reach", "Clicks", "Leads",
                "Conversions", "CTR %", "Cost per lead (Rs.)");
        int r = 1;
        for (ReportDayRowResponse day : days) {
            Row row = sheet.createRow(r++);
            text(row, 0, day.date().toString(), null);
            number(row, 1, day.spend(), styles.money());
            number(row, 2, day.impressions(), styles.whole());
            number(row, 3, day.reach(), styles.whole());
            number(row, 4, day.clicks(), styles.whole());
            number(row, 5, day.leads(), styles.whole());
            number(row, 6, day.conversions(), styles.whole());
            number(row, 7, day.ctr(), styles.percent());
            number(row, 8, day.costPerLead(), styles.money());
        }
        sheet.createFreezePane(1, 1);
        for (int i = 0; i < 9; i++) {
            sheet.setColumnWidth(i, 16 * 256);
        }
    }

    // ------------------------------------------------------------------ cells and styles

    private XlsxStyles styles(XSSFWorkbook workbook) {
        DataFormat format = workbook.createDataFormat();

        Font bold = workbook.createFont();
        bold.setBold(true);
        Font big = workbook.createFont();
        big.setBold(true);
        big.setFontHeightInPoints((short) 13);

        CellStyle title = workbook.createCellStyle();
        title.setFont(big);
        CellStyle head = workbook.createCellStyle();
        head.setFont(bold);
        CellStyle money = workbook.createCellStyle();
        money.setDataFormat(format.getFormat("#,##0.00"));
        CellStyle whole = workbook.createCellStyle();
        whole.setDataFormat(format.getFormat("#,##0"));
        CellStyle percent = workbook.createCellStyle();
        percent.setDataFormat(format.getFormat("0.00"));
        return new XlsxStyles(title, head, money, whole, percent);
    }

    private static void headRow(Row row, XlsxStyles styles, String... heads) {
        for (int i = 0; i < heads.length; i++) {
            text(row, i, heads[i], styles.head());
        }
    }

    private static void text(Row row, int column, String value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value == null ? "" : value);
        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    private static void number(Row row, int column, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue(value.doubleValue());
        cell.setCellStyle(style);
    }

    private static void number(Row row, int column, long value, CellStyle style) {
        Cell cell = row.createCell(column);
        cell.setCellValue((double) value);
        cell.setCellStyle(style);
    }
}
