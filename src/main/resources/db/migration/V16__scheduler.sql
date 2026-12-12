-- V16: job run history (Step 19).
-- One row per run of a scheduled job. UNIQUE (job_name, run_key) is what makes every job safe to run twice:
-- the second attempt with the same run_key cannot insert a row, so it does nothing.
-- run_key examples: "2026-12-12" (daily jobs), "2026-12-12T09" (hourly job), "campaign-17-2026-12-12" (one warning per campaign per day).
-- A FAILED run, or a STARTED run older than 2 hours (the server died), may be taken again.

CREATE TABLE job_runs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    job_name    VARCHAR(60)  NOT NULL,
    run_key     VARCHAR(100) NOT NULL,
    status      VARCHAR(10)  NOT NULL COMMENT 'STARTED, DONE or FAILED',
    started_at  DATETIME(6)  NOT NULL,
    finished_at DATETIME(6)  NULL,
    message     VARCHAR(500) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_job_runs UNIQUE (job_name, run_key),
    INDEX idx_job_runs_started (started_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
