package com.DM.CRM.repository;

import com.DM.CRM.dto.responseDto.ActivityResponse;
import com.DM.CRM.dto.responseDto.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/** Plain JDBC: Hibernate's tenant filter does not apply here, so every caller must pass the scope. */
@Repository
public class ActivityRepository {

    private static final String ROWS = "(select agency_id, user_id, user_name, role, method as action, path, ip, "
            + "created_at from activity_events union all "
            + "select l.agency_id, l.user_id, coalesce(u.full_name, l.email), coalesce(u.role, ''), "
            + "if(l.success = 1, 'LOGIN', 'LOGIN_FAILED'), '/api/auth/login', l.ip_address, l.created_at "
            + "from login_attempts l left join users u on u.id = l.user_id) x";

    private final JdbcTemplate jdbc;

    public ActivityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(Long userId, String method, String path, String ip, String userAgent) {
        jdbc.update("insert into activity_events (agency_id, user_id, user_name, role, method, path, ip, user_agent, "
                        + "created_at) select agency_id, id, full_name, role, ?, ?, ?, ?, utc_timestamp(6) from users where id = ?",
                method, cut(path), ip, cut(userAgent), userId);
    }

    private static String cut(String s) {
        return s == null || s.length() <= 255 ? s : s.substring(0, 255);
    }

    /** agencyId null = all agencies (Super Admin only). userId null = every user in scope. */
    public PageResponse<ActivityResponse> search(Long agencyId, Long userId, boolean hidePlatform,
                                                 Timestamp from, Timestamp to, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();
        add(where, args, "agency_id = ?", agencyId);
        add(where, args, "user_id = ?", userId);
        add(where, args, "created_at >= ?", from);
        add(where, args, "created_at < ?", to);
        if (hidePlatform) {
            where.append(" and role <> 'SUPER_ADMIN'");
        }
        int s = Math.min(Math.max(size, 1), 100);
        int p = Math.max(page, 0);
        long total = jdbc.queryForObject("select count(*) from " + ROWS + where, Long.class, args.toArray());
        args.add(s);
        args.add((long) p * s);
        List<ActivityResponse> content = jdbc.query(
                "select * from " + ROWS + where + " order by created_at desc limit ? offset ?",
                (rs, i) -> new ActivityResponse(rs.getObject("agency_id", Long.class), rs.getObject("user_id", Long.class),
                        rs.getString("user_name"), rs.getString("role"), rs.getString("action"),
                        rs.getString("path"), rs.getString("ip"), rs.getTimestamp("created_at").toInstant()),
                args.toArray());
        int pages = (int) ((total + s - 1) / s);
        return new PageResponse<>(content, p, s, total, pages, p + 1 >= pages);
    }

    private static void add(StringBuilder where, List<Object> args, String clause, Object value) {
        if (value != null) {
            where.append(" and ").append(clause);
            args.add(value);
        }
    }
}