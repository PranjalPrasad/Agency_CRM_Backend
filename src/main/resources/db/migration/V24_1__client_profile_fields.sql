-- V24_1: client module. V24 is not edited. V25 to V30 stay free for the next developer.

ALTER TABLE clients
    ADD COLUMN package_name VARCHAR(60) NULL,
    ADD COLUMN tax_id       VARCHAR(40) NULL;

-- Notes now live in the communication timeline. Old rows are copied; client_notes is kept as a backup.
INSERT INTO communications (agency_id, client_id, type, comm_date, title, detail, done,
                            logged_by_user_id, logged_by_name, created_at, updated_at, created_by)
SELECT n.agency_id, n.client_id, 'NOTE', DATE(n.created_at), LEFT(n.note, 200), n.note, 0,
       n.created_by, COALESCE(u.full_name, 'Unknown'), n.created_at, n.created_at, n.created_by
FROM client_notes n
LEFT JOIN users u ON u.id = n.created_by;

-- What changed, shown on the History screen. No foreign key to clients on purpose: history must stay.
CREATE TABLE client_history (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id   BIGINT       NOT NULL,
    client_id   BIGINT       NOT NULL,
    client_name VARCHAR(150) NOT NULL,
    action      VARCHAR(30)  NOT NULL,
    detail      TEXT         NOT NULL,
    actor_name  VARCHAR(120) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    created_by  BIGINT       NULL,
    updated_by  BIGINT       NULL,
    PRIMARY KEY (id),
    KEY idx_client_history (agency_id, client_id, id),
    CONSTRAINT fk_client_history_agency FOREIGN KEY (agency_id) REFERENCES agencies (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Excel/CSV import: the preview is stored here, clients are created only on commit.
CREATE TABLE import_jobs (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id     BIGINT       NOT NULL,
    type          VARCHAR(20)  NOT NULL,
    file_name     VARCHAR(200) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    rows_json     MEDIUMTEXT   NOT NULL,
    created_count INT          NOT NULL DEFAULT 0,
    skipped_count INT          NOT NULL DEFAULT 0,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    created_by    BIGINT       NULL,
    updated_by    BIGINT       NULL,
    PRIMARY KEY (id),
    KEY idx_import_jobs (agency_id, type, id),
    CONSTRAINT fk_import_jobs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;