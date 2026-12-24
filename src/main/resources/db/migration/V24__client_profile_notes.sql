ALTER TABLE clients
    ADD COLUMN country       VARCHAR(2)   NULL,
    ADD COLUMN currency      VARCHAR(3)   NULL,
    ADD COLUMN time_zone     VARCHAR(60)  NULL,
    ADD COLUMN business_type VARCHAR(80)  NULL,
    ADD COLUMN project_start DATE         NULL,
    ADD COLUMN project_end   DATE         NULL,
    ADD COLUMN delay_days    INT          NULL,
    ADD COLUMN package_link  VARCHAR(500) NULL;

CREATE TABLE client_notes (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    agency_id  BIGINT        NOT NULL,
    client_id  BIGINT        NOT NULL,
    note       VARCHAR(2000) NOT NULL,
    created_by BIGINT        NOT NULL,
    created_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    KEY idx_client_notes (agency_id, client_id, created_at),
    CONSTRAINT fk_client_notes_client FOREIGN KEY (client_id) REFERENCES clients (id) ON DELETE CASCADE
);