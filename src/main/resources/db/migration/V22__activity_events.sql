CREATE TABLE activity_events (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id   BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    user_name   VARCHAR(120) NOT NULL,
    role        VARCHAR(30)  NOT NULL,
    method      VARCHAR(10)  NOT NULL,
    path        VARCHAR(255) NOT NULL,
    ip          VARCHAR(45)  NULL,
    user_agent  VARCHAR(255) NULL,
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_activity_agency (agency_id, created_at),
    KEY idx_activity_user (user_id, created_at)
);