-- Runs after V24 and before V25 (V25 to V30 are reserved for the module work).
ALTER TABLE clients
    ADD COLUMN plan   VARCHAR(40) NULL,
    ADD COLUMN tax_id VARCHAR(30) NULL;

ALTER TABLE client_notes
    ADD COLUMN kind VARCHAR(30) NOT NULL DEFAULT 'Note';

ALTER TABLE users
    ADD COLUMN email_verify_hash       CHAR(64)    NULL,
    ADD COLUMN email_verify_expires_at DATETIME(6) NULL,
    ADD INDEX idx_users_email_verify (email_verify_hash);

ALTER TABLE agencies
    ADD COLUMN trial_ends_at DATETIME(6) NULL;