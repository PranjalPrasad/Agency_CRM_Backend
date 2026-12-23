package com.DM.CRM.exporter;

import com.DM.CRM.tenant.TenantContext;
import com.DM.CRM.dto.responseDto.ExportZipResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSetMetaData;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds the data export ZIP: one CSV file per kind of record, plus a README.txt.
 * Only the tables in TABLES are read (a fixed list, so no outside text ever goes into the SQL).
 * Users, passwords, tokens, ad-account connections and the audit log are NOT in the list on purpose.
 * Media files are listed as records only (names and sizes), not the image and video bytes.
 * Table name maps to the column that holds the client: "id" for the clients table, "client_id" for the others.
 */
@Component
public class ExportZipBuilder {

    private static final Map<String, String> TABLES = new LinkedHashMap<>();
    private static final int MAX_ROWS_PER_TABLE = 200_000;

    static {
        TABLES.put("clients", "id");
        TABLES.put("client_contacts", "client_id");
        TABLES.put("communications", "client_id");
        TABLES.put("categories", "client_id");
        TABLES.put("products", "client_id");
        TABLES.put("product_price_history", "client_id");
        TABLES.put("media_files", "client_id");
        TABLES.put("creatives", "client_id");
        TABLES.put("creative_versions", "client_id");
        TABLES.put("creative_comments", "client_id");
        TABLES.put("approvals", "client_id");
        TABLES.put("campaigns", "client_id");
        TABLES.put("campaign_metrics", "client_id");
        TABLES.put("experiments", "client_id");
        TABLES.put("learnings", "client_id");
        TABLES.put("leads", "client_id");
        TABLES.put("lead_activities", "client_id");
        TABLES.put("client_plans", "client_id");
        TABLES.put("invoices", "client_id");
        TABLES.put("invoice_items", "client_id");
        TABLES.put("payments", "client_id");
        TABLES.put("tasks", "client_id");
    }

    private final JdbcTemplate jdbcTemplate;

    public ExportZipBuilder(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** clientId empty = every client. scopeLabel and createdOn are only written into README.txt. */
    public ExportZipResult build(Long clientId, String scopeLabel, String createdOn) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int totalRows = 0;
        StringBuilder readme = new StringBuilder();
        readme.append("CRM data export\r\nScope: ").append(scopeLabel).append("\r\nCreated: ").append(createdOn)
                .append("\r\n\r\nFiles (rows):\r\n");
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> table : TABLES.entrySet()) {
                StringBuilder csv = new StringBuilder();
                int rows = readTable(table.getKey(), table.getValue(), clientId, csv);
                zip.putNextEntry(new ZipEntry(table.getKey() + ".csv"));
                zip.write(csv.toString().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                totalRows += rows;
                readme.append(table.getKey()).append(".csv  ").append(rows).append("\r\n");
            }
            zip.putNextEntry(new ZipEntry("README.txt"));
            zip.write(readme.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException ex) {
            throw new IllegalStateException("The export file could not be created", ex);
        }
        return new ExportZipResult(bytes.toByteArray(), totalRows);
    }

    /**
     * Writes one table as CSV text into csv (header line first, even when the table has no rows) and returns the row count.
     * The text starts with a byte order mark, so Excel shows Indian names correctly.
     */
    private int readTable(String table, String clientColumn, Long clientId, StringBuilder csv) {
        String sql = "select * from `" + table + "`" + " where agency_id = ?"
                + (clientId == null ? "" : " and `" + clientColumn + "` = ?");
        // plain JDBC skips Hibernate's tenant filter, so the agency is added by hand
        Long agencyId = TenantContext.requireAgencyId();
        Object[] args = clientId == null ? new Object[]{agencyId} : new Object[]{agencyId, clientId};
        csv.append('\uFEFF');
        ResultSetExtractor<Integer> extractor = rs -> {
            ResultSetMetaData meta = rs.getMetaData();
            int columns = meta.getColumnCount();
            for (int i = 1; i <= columns; i++) {
                if (i > 1) {
                    csv.append(',');
                }
                csv.append(cell(meta.getColumnLabel(i)));
            }
            csv.append("\r\n");
            int rows = 0;
            while (rows < MAX_ROWS_PER_TABLE && rs.next()) {
                for (int i = 1; i <= columns; i++) {
                    if (i > 1) {
                        csv.append(',');
                    }
                    csv.append(cell(rs.getString(i)));
                }
                csv.append("\r\n");
                rows++;
            }
            return rows;
        };
        Integer rows = jdbcTemplate.query(sql, extractor, args);
        return rows == null ? 0 : rows;
    }

    /**
     * One CSV cell. Quotes when needed. Stops spreadsheet formula injection: text that starts with = or @, or with + or -
     * and is not a plain number or phone number, gets a leading apostrophe. Phone numbers such as +919876543210 stay as they are.
     */
    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        String safe = value;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            boolean risky = first == '=' || first == '@'
                    || ((first == '+' || first == '-') && !safe.matches("^[+-]?[0-9][0-9 .\\-]*$"));
            if (risky) {
                safe = "'" + safe;
            }
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r") || safe.contains("\t")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}