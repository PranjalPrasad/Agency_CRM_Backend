package com.DM.CRM.controller;

import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import com.DM.CRM.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Cross-agency, so plain JDBC. The platform workspace is never listed or changed. */
@RestController
@RequestMapping("/api/admin/agencies")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AdminAgencyController {

    private static final String SELECT = "select a.id, a.name, a.slug, a.status, a.country, a.default_currency, a.created_at, "
            + "(select u.email from users u where u.agency_id = a.id and u.role = 'AGENCY_ADMIN' order by u.id limit 1) as admin_email, "
            + "(select count(*) from users u where u.agency_id = a.id and u.status = 'ACTIVE') as users_used, "
            + "(select count(*) from clients c where c.agency_id = a.id) as clients_used from agencies a";

    private final JdbcTemplate jdbc;

    private final AuditService audit;

    public AdminAgencyController(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @GetMapping
    public ApiResponse<PageResponse<Map<String, Object>>> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort, @RequestParam(required = false) String q,
            @RequestParam(required = false) String status, @RequestParam(required = false) String country) {
        StringBuilder where = new StringBuilder(" where a.platform_owner = 0");
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            where.append(" and (a.name like ? or a.slug like ?)");
            args.add("%" + q.trim() + "%");
            args.add("%" + q.trim() + "%");
        }
        if (status != null && !status.isBlank()) {
            where.append(" and a.status = ?");
            args.add(status);
        }
        if (country != null && !country.isBlank()) {
            where.append(" and a.country = ?");
            args.add(country);
        }
        int s = Math.min(Math.max(size, 1), 100);
        int p = Math.max(page, 0);
        long total = jdbc.queryForObject("select count(*) from agencies a" + where, Long.class, args.toArray());
        // only fixed column names reach the SQL
        String order = (sort.startsWith("name") ? "a.name" : "a.created_at") + (sort.endsWith(",asc") ? " asc" : " desc");
        args.add(s);
        args.add((long) p * s);
        List<Map<String, Object>> content = jdbc.query(SELECT + where + " order by " + order + " limit ? offset ?",
                (rs, i) -> row(rs), args.toArray());
        int pages = (int) ((total + s - 1) / s);
        return ApiResponse.success(new PageResponse<>(content, p, s, total, pages, p + 1 >= pages));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        Map<String, Object> out = new LinkedHashMap<>(jdbc.queryForMap(
                "select count(*) as total, coalesce(sum(status = 'ACTIVE'), 0) as active, "
                        + "coalesce(sum(status = 'TRIAL'), 0) as trial from agencies where platform_owner = 0"));
        // billing arrives with module P5
        out.put("pastDue", 0);
        out.put("mrr", 0);
        out.put("currency", "INR");
        return ApiResponse.success(out);
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.query(SELECT + " where a.platform_owner = 0 and a.id = ?",
                (rs, i) -> row(rs), id);
        if (rows.isEmpty()) {
            throw notFound();
        }
        return ApiResponse.success(rows.get(0));
    }

    @PostMapping("/{id}/suspend")
    public ApiResponse<Void> suspend(@PathVariable Long id) {
        return setStatus(id, "SUSPENDED");
    }

    @PostMapping("/{id}/activate")
    public ApiResponse<Void> activate(@PathVariable Long id) {
        return setStatus(id, "ACTIVE");
    }

    private ApiResponse<Void> setStatus(Long id, String status) {
        int changed = jdbc.update("update agencies set status = ?, updated_at = utc_timestamp(6) "
                        + "where id = ? and platform_owner = 0 and not (status = 'TRIAL' and ? = 'ACTIVE')",
                status, id, status);
        if (changed == 0) {
            Integer exists = jdbc.queryForObject(
                    "select count(*) from agencies where id = ? and platform_owner = 0", Integer.class, id);
            if (exists == null || exists == 0) {
                throw notFound();
            }
            throw new AppException("ON_TRIAL", "This agency is on trial and already active.", HttpStatus.CONFLICT);
        }
        audit.record(AuditCategory.SECURITY, null, id, "Agency " + id + " set to " + status);
        return ApiResponse.success(null, "Agency is now " + status);
    }

    private static AppException notFound() {
        return new AppException("NOT_FOUND", "Agency not found", HttpStatus.NOT_FOUND);
    }

    private static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getLong("id"));
        m.put("name", rs.getString("name"));
        m.put("subdomain", rs.getString("slug"));
        m.put("status", rs.getString("status"));
        m.put("country", rs.getString("country"));
        m.put("currency", rs.getString("default_currency"));
        m.put("adminEmail", rs.getString("admin_email"));
        m.put("plan", null);
        m.put("mrr", 0);
        m.put("usage", Map.of("users", Map.of("used", rs.getLong("users_used")),
                "clients", Map.of("used", rs.getLong("clients_used"))));
        m.put("createdAt", rs.getTimestamp("created_at").toInstant());
        return m;
    }
}