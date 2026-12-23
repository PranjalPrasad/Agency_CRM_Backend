package com.DM.CRM.render;

import com.DM.CRM.service.AgencyProfile;
import com.DM.CRM.dto.responseDto.MetricsSummaryResponse;
import com.DM.CRM.dto.responseDto.ReportCountResponse;
import com.DM.CRM.dto.responseDto.ReportDayRowResponse;
import com.DM.CRM.dto.responseDto.ReportPerformanceResponse;
import com.DM.CRM.dto.responseDto.ReportRowResponse;
import com.DM.CRM.util.CsvUtil;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Report as one CSV file with several blocks (summary, by client, by campaign, by platform, by day, leads).
 * UTF-8 with a byte order mark, so Excel opens Indian names correctly. Every text goes through CsvUtil.escape,
 * which also stops spreadsheet formula injection.
 */
@Component
public class ReportCsvRenderer {

    private static final String[] ROW_HEADS = {"Spend", "Impressions", "Clicks", "Leads", "Conversions",
            "CTR %", "CPC", "Cost per lead", "Conversion rate %"};

    private final AgencyProfile agency;

    public ReportCsvRenderer(AgencyProfile agency) {
        this.agency = agency;
    }

    public byte[] render(ReportPerformanceResponse data) {
        StringBuilder out = new StringBuilder();
        line(out, agency.name() + " performance report");
        line(out, "Scope", data.scopeLabel());
        line(out, "Period", data.from() + " to " + data.to());
        blank(out);

        line(out, "Summary");
        line(out, ROW_HEADS);
        MetricsSummaryResponse t = data.totals();
        line(out, t.spend().toPlainString(), String.valueOf(t.impressions()), String.valueOf(t.clicks()),
                String.valueOf(t.leads()), String.valueOf(t.conversions()), t.ctr().toPlainString(),
                t.cpc().toPlainString(), t.costPerLead().toPlainString(), t.conversionRate().toPlainString());

        rowBlock(out, "By client", "Client", data.byClient());
        rowBlock(out, "By campaign", "Campaign", data.byCampaign());
        rowBlock(out, "By platform", "Platform", data.byPlatform());

        if (!data.byDay().isEmpty()) {
            blank(out);
            line(out, "By day");
            line(out, "Date", "Spend", "Impressions", "Reach", "Clicks", "Leads", "Conversions", "CTR %", "Cost per lead");
            for (ReportDayRowResponse day : data.byDay()) {
                line(out, day.date().toString(), day.spend().toPlainString(), String.valueOf(day.impressions()),
                        String.valueOf(day.reach()), String.valueOf(day.clicks()), String.valueOf(day.leads()),
                        String.valueOf(day.conversions()), day.ctr().toPlainString(), day.costPerLead().toPlainString());
            }
        }

        blank(out);
        line(out, "Leads received in this period");
        line(out, "Received", "Open", "Won", "Lost");
        line(out, String.valueOf(data.leads().received()), String.valueOf(data.leads().open()),
                String.valueOf(data.leads().won()), String.valueOf(data.leads().lost()));
        List<ReportCountResponse> sources = data.leads().bySource();
        if (!sources.isEmpty()) {
            blank(out);
            line(out, "Leads by source");
            line(out, "Source", "Leads");
            for (ReportCountResponse source : sources) {
                line(out, source.label(), String.valueOf(source.count()));
            }
        }

        byte[] body = out.toString().getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        return withBom;
    }

    private void rowBlock(StringBuilder out, String title, String firstHead, List<ReportRowResponse> rows) {
        if (rows.isEmpty()) {
            return;
        }
        blank(out);
        line(out, title);
        String[] heads = new String[ROW_HEADS.length + 1];
        heads[0] = firstHead;
        System.arraycopy(ROW_HEADS, 0, heads, 1, ROW_HEADS.length);
        line(out, heads);
        for (ReportRowResponse row : rows) {
            line(out, row.name() == null ? "" : row.name(), row.spend().toPlainString(),
                    String.valueOf(row.impressions()), String.valueOf(row.clicks()), String.valueOf(row.leads()),
                    String.valueOf(row.conversions()), row.ctr().toPlainString(), row.cpc().toPlainString(),
                    row.costPerLead().toPlainString(), row.conversionRate().toPlainString());
        }
    }

    private static void line(StringBuilder out, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(CsvUtil.escape(cells[i]));
        }
        out.append("\r\n");
    }

    private static void blank(StringBuilder out) {
        out.append("\r\n");
    }
}
