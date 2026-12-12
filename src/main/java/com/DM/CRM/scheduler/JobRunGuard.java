package com.DM.CRM.scheduler;

import com.DM.CRM.dto.responseDto.JobRunResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Keeps job_runs. One row per (job, run key). The unique key makes a job safe to run twice, and safe when two
 * servers run at the same moment: only one INSERT can win. Plain JDBC with the database clock (now(6)), so server
 * time zones cannot disturb the stale-run check.
 */
@Component
public class JobRunGuard {

    private static final int STALE_HOURS = 2;
    private static final int MESSAGE_MAX = 480;

    private final JdbcTemplate jdbcTemplate;

    public JobRunGuard(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * True if THIS caller may run the job now. False if the same key is running or already done.
     * A FAILED run, or a STARTED run older than 2 hours, may be taken again.
     */
    public boolean tryStart(String jobName, String runKey) {
        int inserted = jdbcTemplate.update(
                "insert ignore into job_runs (job_name, run_key, status, started_at) values (?, ?, 'STARTED', now(6))",
                jobName, runKey);
        if (inserted == 1) {
            return true;
        }
        int retaken = jdbcTemplate.update(
                "update job_runs set status = 'STARTED', started_at = now(6), finished_at = null, message = null "
                        + "where job_name = ? and run_key = ? and (status = 'FAILED' "
                        + "or (status = 'STARTED' and started_at < now(6) - interval " + STALE_HOURS + " hour))",
                jobName, runKey);
        return retaken == 1;
    }

    /** For "do this only once" markers, such as one warning per campaign per day. True only for the first caller. */
    public boolean claimOnce(String jobName, String runKey) {
        return jdbcTemplate.update(
                "insert ignore into job_runs (job_name, run_key, status, started_at, finished_at) "
                        + "values (?, ?, 'DONE', now(6), now(6))", jobName, runKey) == 1;
    }

    public void finish(String jobName, String runKey, boolean ok, String message) {
        jdbcTemplate.update("update job_runs set status = ?, finished_at = now(6), message = ? where job_name = ? and run_key = ?",
                ok ? "DONE" : "FAILED", cut(message), jobName, runKey);
    }

    /** Newest first. jobName empty = all jobs. Times are database server time. */
    public List<JobRunResponse> recent(String jobName, int limit) {
        int size = Math.min(Math.max(limit, 1), 200);
        String sql = "select job_name, run_key, status, started_at, finished_at, message from job_runs "
                + (jobName == null ? "" : "where job_name = ? ") + "order by id desc limit " + size;
        Object[] args = jobName == null ? new Object[0] : new Object[]{jobName};
        return jdbcTemplate.query(sql, (rs, row) -> new JobRunResponse(
                rs.getString("job_name"),
                rs.getString("run_key"),
                rs.getString("status"),
                rs.getObject("started_at", LocalDateTime.class),
                rs.getObject("finished_at", LocalDateTime.class),
                rs.getString("message")), args);
    }

    /** Housekeeping: removes history older than the given number of days. Returns how many rows went. */
    public int purgeOlderThan(int days) {
        return jdbcTemplate.update("delete from job_runs where started_at < now(6) - interval " + Math.max(days, 7) + " day");
    }

    private static String cut(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MESSAGE_MAX ? value : value.substring(0, MESSAGE_MAX - 3) + "...";
    }
}
