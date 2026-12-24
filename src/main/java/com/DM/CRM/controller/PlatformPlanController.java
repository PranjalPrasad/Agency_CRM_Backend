package com.DM.CRM.controller;

import com.DM.CRM.dto.requestDto.PlatformPlanRequest;
import com.DM.CRM.dto.responseDto.ApiResponse;
import com.DM.CRM.exception.AppException;
import com.DM.CRM.security.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What agencies pay the platform. Separate from /api/plans, which is what clients pay an agency. */
@RestController
public class PlatformPlanController {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final CurrentUserService currentUser;

    public PlatformPlanController(JdbcTemplate jdbc, JsonMapper json, CurrentUserService currentUser) {
        this.jdbc = jdbc;
        this.json = json;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/admin/plans")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> all() {
        return ApiResponse.success(plans("select id, status, data from platform_plans order by id"));
    }

    @PostMapping("/api/admin/plans")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> create(@Valid @RequestBody PlatformPlanRequest r) {
        check(r);
        jdbc.update("insert into platform_plans (name, status, is_public, data, created_at) "
                        + "values (?, ?, ?, ?, utc_timestamp(6))",
                r.name().trim(), r.status(), Boolean.TRUE.equals(r.isPublic()), json.writeValueAsString(r));
        return ApiResponse.success(null, "Plan created");
    }

    @PutMapping("/api/admin/plans/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody PlatformPlanRequest r) {
        check(r);
        found(jdbc.update("update platform_plans set name = ?, status = ?, is_public = ?, data = ? where id = ?",
                r.name().trim(), r.status(), Boolean.TRUE.equals(r.isPublic()), json.writeValueAsString(r), id));
        return ApiResponse.success(null, "Plan saved");
    }

    /** Archives instead of deleting, because agencies may still be on the plan. */
    @DeleteMapping("/api/admin/plans/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> archive(@PathVariable Long id) {
        found(jdbc.update("update platform_plans set status = 'ARCHIVED' where id = ?", id));
        return ApiResponse.success(null, "Plan archived");
    }

    @GetMapping("/api/platform/plans")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> offered() {
        return ApiResponse.success(plans(
                "select id, status, data from platform_plans where status = 'ACTIVE' and is_public = 1 order by id"));
    }

    @GetMapping("/api/agency/subscription")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<Map<String, Object>> subscription() {
        Long agencyId = currentUser.getAgencyId();
        Map<String, Object> out = new LinkedHashMap<>(jdbc.queryForMap(
                "select status from agencies where id = ?", agencyId));
        jdbc.queryForList("select s.plan_id, s.cycle, p.name from agency_subscriptions s "
                        + "join platform_plans p on p.id = s.plan_id where s.agency_id = ?", agencyId)
                .forEach(row -> {
                    out.put("planId", row.get("plan_id"));
                    out.put("planName", row.get("name"));
                    out.put("cycle", row.get("cycle"));
                });
        return ApiResponse.success(out);
    }

    /** Free only during the trial. Paid changes need the payment step, which is not built yet. */
    @PostMapping("/api/agency/subscription/change")
    @PreAuthorize("hasRole('AGENCY_ADMIN')")
    public ApiResponse<Void> change(@RequestBody Change body) {
        Long agencyId = currentUser.getAgencyId();
        String status = jdbc.queryForObject("select status from agencies where id = ?", String.class, agencyId);
        if (!"TRIAL".equals(status)) {
            throw new AppException("PAYMENT_REQUIRED", "Plan changes need payment, which is not available yet.",
                    HttpStatus.PAYMENT_REQUIRED);
        }
        found(jdbc.queryForObject("select count(*) from platform_plans where id = ? and status = 'ACTIVE' "
                + "and is_public = 1", Integer.class, body.planId()));
        String cycle = "YEARLY".equalsIgnoreCase(body.cycle()) ? "YEARLY" : "MONTHLY";
        jdbc.update("insert into agency_subscriptions (agency_id, plan_id, cycle, updated_at) "
                        + "values (?, ?, ?, utc_timestamp(6)) on duplicate key update plan_id = ?, cycle = ?, "
                        + "updated_at = utc_timestamp(6)",
                agencyId, body.planId(), cycle, body.planId(), cycle);
        return ApiResponse.success(null, "Plan selected");
    }

    public record Change(Long planId, String cycle) {
    }

    private void check(PlatformPlanRequest r) {
        if ("ACTIVE".equals(r.status()) && (r.prices() == null || r.prices().isEmpty())) {
            throw new AppException("PRICE_REQUIRED", "Add at least one price before activating.",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private static void found(int rows) {
        if (rows == 0) {
            throw new AppException("NOT_FOUND", "Plan not found", HttpStatus.NOT_FOUND);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> plans(String sql) {
        return jdbc.query(sql, (rs, i) -> {
            Map<String, Object> plan = new LinkedHashMap<String, Object>(json.readValue(rs.getString("data"), Map.class));
            plan.put("id", rs.getLong("id"));
            plan.put("status", rs.getString("status")); // archiving changes only the column
            return plan;
        });
    }
}