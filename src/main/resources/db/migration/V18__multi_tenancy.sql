-- V18: multi-agency (multi-tenant) foundation.
-- One database, one schema, an agency_id on every tenant table. Hibernate filters on it (see TenantEntity).
-- Existing data becomes Agency 1 = Kunash Media. Agency 2 is the built-in platform workspace (Super Admin users).
-- Not changed here: users.email stays globally unique (one email = one agency in version 1).
-- NOT tenant tables: agencies, login_attempts (own nullable agency_id), mfa_secrets, refresh_tokens, job_runs.

CREATE TABLE agencies (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    name             VARCHAR(150) NOT NULL,
    slug             VARCHAR(63)  NOT NULL COMMENT 'Sub-domain: slug.yourapp.com',
    status           VARCHAR(20)  NOT NULL COMMENT 'TRIAL, ACTIVE, SUSPENDED or CANCELLED',
    platform_owner   TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '1 = the built-in platform workspace (Super Admin)',
    country          VARCHAR(2)   NULL,
    default_currency VARCHAR(3)   NOT NULL DEFAULT 'INR',
    timezone         VARCHAR(60)  NOT NULL DEFAULT 'UTC',
    address          VARCHAR(255) NULL,
    tax_id           VARCHAR(30)  NULL,
    state            VARCHAR(80)  NULL,
    email            VARCHAR(190) NULL,
    phone            VARCHAR(30)  NULL,
    bank_name        VARCHAR(120) NULL,
    account_name     VARCHAR(120) NULL,
    account_number   VARCHAR(40)  NULL,
    ifsc             VARCHAR(20)  NULL,
    upi_id           VARCHAR(80)  NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    created_by       BIGINT       NULL,
    updated_by       BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_agencies_slug UNIQUE (slug)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Agency 1 keeps all existing data. Fill tax_id, address, bank details in Settings / by hand after the migration:
-- they used to come from app.agency.* and are not in the database.
INSERT INTO agencies (id, name, slug, status, platform_owner, country, default_currency, timezone, state, created_at, updated_at)
VALUES (1, 'Kunash Media', 'kunash-media', 'ACTIVE', 0, 'IN', 'INR', 'Asia/Kolkata', 'Maharashtra', utc_timestamp(6), utc_timestamp(6));

INSERT INTO agencies (id, name, slug, status, platform_owner, country, default_currency, timezone, created_at, updated_at)
VALUES (2, 'Platform', 'platform', 'ACTIVE', 1, NULL, 'USD', 'UTC', utc_timestamp(6), utc_timestamp(6));

ALTER TABLE agencies AUTO_INCREMENT = 100;

-- ---------------------------------------------------------------- agency_id on every tenant table

ALTER TABLE `activity_rules` ADD COLUMN agency_id BIGINT NULL;
UPDATE `activity_rules` SET agency_id = 1;
ALTER TABLE `activity_rules` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_activity_rules_agency (agency_id),
    ADD CONSTRAINT fk_activity_rules_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `ad_accounts` ADD COLUMN agency_id BIGINT NULL;
UPDATE `ad_accounts` SET agency_id = 1;
ALTER TABLE `ad_accounts` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_ad_accounts_agency (agency_id),
    ADD CONSTRAINT fk_ad_accounts_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `addons` ADD COLUMN agency_id BIGINT NULL;
UPDATE `addons` SET agency_id = 1;
ALTER TABLE `addons` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_addons_agency (agency_id),
    ADD CONSTRAINT fk_addons_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `ai_chat_log` ADD COLUMN agency_id BIGINT NULL;
UPDATE `ai_chat_log` SET agency_id = 1;
ALTER TABLE `ai_chat_log` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_ai_chat_log_agency (agency_id),
    ADD CONSTRAINT fk_ai_chat_log_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `approvals` ADD COLUMN agency_id BIGINT NULL;
UPDATE `approvals` SET agency_id = 1;
ALTER TABLE `approvals` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_approvals_agency (agency_id),
    ADD CONSTRAINT fk_approvals_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `audit_logs` ADD COLUMN agency_id BIGINT NULL;
UPDATE `audit_logs` SET agency_id = 1;
ALTER TABLE `audit_logs` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_audit_logs_agency (agency_id),
    ADD CONSTRAINT fk_audit_logs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `campaign_creatives` ADD COLUMN agency_id BIGINT NULL;
UPDATE `campaign_creatives` SET agency_id = 1;
ALTER TABLE `campaign_creatives` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_campaign_creatives_agency (agency_id),
    ADD CONSTRAINT fk_campaign_creatives_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `campaign_metrics` ADD COLUMN agency_id BIGINT NULL;
UPDATE `campaign_metrics` SET agency_id = 1;
ALTER TABLE `campaign_metrics` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_campaign_metrics_agency (agency_id),
    ADD CONSTRAINT fk_campaign_metrics_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `campaigns` ADD COLUMN agency_id BIGINT NULL;
UPDATE `campaigns` SET agency_id = 1;
ALTER TABLE `campaigns` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_campaigns_agency (agency_id),
    ADD CONSTRAINT fk_campaigns_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `categories` ADD COLUMN agency_id BIGINT NULL;
UPDATE `categories` SET agency_id = 1;
ALTER TABLE `categories` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_categories_agency (agency_id),
    ADD CONSTRAINT fk_categories_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `client_contacts` ADD COLUMN agency_id BIGINT NULL;
UPDATE `client_contacts` SET agency_id = 1;
ALTER TABLE `client_contacts` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_client_contacts_agency (agency_id),
    ADD CONSTRAINT fk_client_contacts_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `client_plan_addons` ADD COLUMN agency_id BIGINT NULL;
UPDATE `client_plan_addons` SET agency_id = 1;
ALTER TABLE `client_plan_addons` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_client_plan_addons_agency (agency_id),
    ADD CONSTRAINT fk_client_plan_addons_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `client_plans` ADD COLUMN agency_id BIGINT NULL;
UPDATE `client_plans` SET agency_id = 1;
ALTER TABLE `client_plans` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_client_plans_agency (agency_id),
    ADD CONSTRAINT fk_client_plans_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `clients` ADD COLUMN agency_id BIGINT NULL;
UPDATE `clients` SET agency_id = 1;
ALTER TABLE `clients` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_clients_agency (agency_id),
    ADD CONSTRAINT fk_clients_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `communications` ADD COLUMN agency_id BIGINT NULL;
UPDATE `communications` SET agency_id = 1;
ALTER TABLE `communications` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_communications_agency (agency_id),
    ADD CONSTRAINT fk_communications_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `creative_comments` ADD COLUMN agency_id BIGINT NULL;
UPDATE `creative_comments` SET agency_id = 1;
ALTER TABLE `creative_comments` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_creative_comments_agency (agency_id),
    ADD CONSTRAINT fk_creative_comments_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `creative_version_media` ADD COLUMN agency_id BIGINT NULL;
UPDATE `creative_version_media` SET agency_id = 1;
ALTER TABLE `creative_version_media` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_creative_version_media_agency (agency_id),
    ADD CONSTRAINT fk_creative_version_media_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `creative_versions` ADD COLUMN agency_id BIGINT NULL;
UPDATE `creative_versions` SET agency_id = 1;
ALTER TABLE `creative_versions` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_creative_versions_agency (agency_id),
    ADD CONSTRAINT fk_creative_versions_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `creatives` ADD COLUMN agency_id BIGINT NULL;
UPDATE `creatives` SET agency_id = 1;
ALTER TABLE `creatives` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_creatives_agency (agency_id),
    ADD CONSTRAINT fk_creatives_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `experiment_variants` ADD COLUMN agency_id BIGINT NULL;
UPDATE `experiment_variants` SET agency_id = 1;
ALTER TABLE `experiment_variants` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_experiment_variants_agency (agency_id),
    ADD CONSTRAINT fk_experiment_variants_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `experiments` ADD COLUMN agency_id BIGINT NULL;
UPDATE `experiments` SET agency_id = 1;
ALTER TABLE `experiments` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_experiments_agency (agency_id),
    ADD CONSTRAINT fk_experiments_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `export_jobs` ADD COLUMN agency_id BIGINT NULL;
UPDATE `export_jobs` SET agency_id = 1;
ALTER TABLE `export_jobs` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_export_jobs_agency (agency_id),
    ADD CONSTRAINT fk_export_jobs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `export_requests` ADD COLUMN agency_id BIGINT NULL;
UPDATE `export_requests` SET agency_id = 1;
ALTER TABLE `export_requests` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_export_requests_agency (agency_id),
    ADD CONSTRAINT fk_export_requests_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `integration_logs` ADD COLUMN agency_id BIGINT NULL;
UPDATE `integration_logs` SET agency_id = 1;
ALTER TABLE `integration_logs` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_integration_logs_agency (agency_id),
    ADD CONSTRAINT fk_integration_logs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `invoice_items` ADD COLUMN agency_id BIGINT NULL;
UPDATE `invoice_items` SET agency_id = 1;
ALTER TABLE `invoice_items` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_invoice_items_agency (agency_id),
    ADD CONSTRAINT fk_invoice_items_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `invoice_sequences` ADD COLUMN agency_id BIGINT NULL;
UPDATE `invoice_sequences` SET agency_id = 1;
ALTER TABLE `invoice_sequences` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_invoice_sequences_agency (agency_id),
    ADD CONSTRAINT fk_invoice_sequences_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `invoices` ADD COLUMN agency_id BIGINT NULL;
UPDATE `invoices` SET agency_id = 1;
ALTER TABLE `invoices` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_invoices_agency (agency_id),
    ADD CONSTRAINT fk_invoices_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `lead_activities` ADD COLUMN agency_id BIGINT NULL;
UPDATE `lead_activities` SET agency_id = 1;
ALTER TABLE `lead_activities` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_lead_activities_agency (agency_id),
    ADD CONSTRAINT fk_lead_activities_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `leads` ADD COLUMN agency_id BIGINT NULL;
UPDATE `leads` SET agency_id = 1;
ALTER TABLE `leads` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_leads_agency (agency_id),
    ADD CONSTRAINT fk_leads_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `learnings` ADD COLUMN agency_id BIGINT NULL;
UPDATE `learnings` SET agency_id = 1;
ALTER TABLE `learnings` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_learnings_agency (agency_id),
    ADD CONSTRAINT fk_learnings_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `media_files` ADD COLUMN agency_id BIGINT NULL;
UPDATE `media_files` SET agency_id = 1;
ALTER TABLE `media_files` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_media_files_agency (agency_id),
    ADD CONSTRAINT fk_media_files_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `media_folders` ADD COLUMN agency_id BIGINT NULL;
UPDATE `media_folders` SET agency_id = 1;
ALTER TABLE `media_folders` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_media_folders_agency (agency_id),
    ADD CONSTRAINT fk_media_folders_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `meta_connections` ADD COLUMN agency_id BIGINT NULL;
UPDATE `meta_connections` SET agency_id = 1;
ALTER TABLE `meta_connections` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_meta_connections_agency (agency_id),
    ADD CONSTRAINT fk_meta_connections_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `meta_form_links` ADD COLUMN agency_id BIGINT NULL;
UPDATE `meta_form_links` SET agency_id = 1;
ALTER TABLE `meta_form_links` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_meta_form_links_agency (agency_id),
    ADD CONSTRAINT fk_meta_form_links_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `notification_prefs` ADD COLUMN agency_id BIGINT NULL;
UPDATE `notification_prefs` SET agency_id = 1;
ALTER TABLE `notification_prefs` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_notification_prefs_agency (agency_id),
    ADD CONSTRAINT fk_notification_prefs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `notifications` ADD COLUMN agency_id BIGINT NULL;
UPDATE `notifications` SET agency_id = 1;
ALTER TABLE `notifications` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_notifications_agency (agency_id),
    ADD CONSTRAINT fk_notifications_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `oauth_states` ADD COLUMN agency_id BIGINT NULL;
UPDATE `oauth_states` SET agency_id = 1;
ALTER TABLE `oauth_states` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_oauth_states_agency (agency_id),
    ADD CONSTRAINT fk_oauth_states_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `oauth_tokens` ADD COLUMN agency_id BIGINT NULL;
UPDATE `oauth_tokens` SET agency_id = 1;
ALTER TABLE `oauth_tokens` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_oauth_tokens_agency (agency_id),
    ADD CONSTRAINT fk_oauth_tokens_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `payment_links` ADD COLUMN agency_id BIGINT NULL;
UPDATE `payment_links` SET agency_id = 1;
ALTER TABLE `payment_links` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_payment_links_agency (agency_id),
    ADD CONSTRAINT fk_payment_links_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `payments` ADD COLUMN agency_id BIGINT NULL;
UPDATE `payments` SET agency_id = 1;
ALTER TABLE `payments` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_payments_agency (agency_id),
    ADD CONSTRAINT fk_payments_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `pipeline_stages` ADD COLUMN agency_id BIGINT NULL;
UPDATE `pipeline_stages` SET agency_id = 1;
ALTER TABLE `pipeline_stages` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_pipeline_stages_agency (agency_id),
    ADD CONSTRAINT fk_pipeline_stages_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `plan_prices` ADD COLUMN agency_id BIGINT NULL;
UPDATE `plan_prices` SET agency_id = 1;
ALTER TABLE `plan_prices` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_plan_prices_agency (agency_id),
    ADD CONSTRAINT fk_plan_prices_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `plans` ADD COLUMN agency_id BIGINT NULL;
UPDATE `plans` SET agency_id = 1;
ALTER TABLE `plans` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_plans_agency (agency_id),
    ADD CONSTRAINT fk_plans_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `product_price_history` ADD COLUMN agency_id BIGINT NULL;
UPDATE `product_price_history` SET agency_id = 1;
ALTER TABLE `product_price_history` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_product_price_history_agency (agency_id),
    ADD CONSTRAINT fk_product_price_history_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `products` ADD COLUMN agency_id BIGINT NULL;
UPDATE `products` SET agency_id = 1;
ALTER TABLE `products` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_products_agency (agency_id),
    ADD CONSTRAINT fk_products_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `report_schedules` ADD COLUMN agency_id BIGINT NULL;
UPDATE `report_schedules` SET agency_id = 1;
ALTER TABLE `report_schedules` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_report_schedules_agency (agency_id),
    ADD CONSTRAINT fk_report_schedules_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `settings` ADD COLUMN agency_id BIGINT NULL;
UPDATE `settings` SET agency_id = 1;
ALTER TABLE `settings` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_settings_agency (agency_id),
    ADD CONSTRAINT fk_settings_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `task_logs` ADD COLUMN agency_id BIGINT NULL;
UPDATE `task_logs` SET agency_id = 1;
ALTER TABLE `task_logs` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_task_logs_agency (agency_id),
    ADD CONSTRAINT fk_task_logs_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `tasks` ADD COLUMN agency_id BIGINT NULL;
UPDATE `tasks` SET agency_id = 1;
ALTER TABLE `tasks` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_tasks_agency (agency_id),
    ADD CONSTRAINT fk_tasks_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `user_client_access` ADD COLUMN agency_id BIGINT NULL;
UPDATE `user_client_access` SET agency_id = 1;
ALTER TABLE `user_client_access` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_user_client_access_agency (agency_id),
    ADD CONSTRAINT fk_user_client_access_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

ALTER TABLE `users` ADD COLUMN agency_id BIGINT NULL;
UPDATE `users` SET agency_id = 1;
ALTER TABLE `users` MODIFY agency_id BIGINT NOT NULL,
    ADD KEY idx_users_agency (agency_id),
    ADD CONSTRAINT fk_users_agency FOREIGN KEY (agency_id) REFERENCES agencies (id);

-- login attempts are written before the agency is known: nullable, filled when the email belongs to a user
ALTER TABLE login_attempts ADD COLUMN agency_id BIGINT NULL, ADD KEY idx_login_attempts_agency (agency_id);
UPDATE login_attempts la JOIN users u ON u.id = la.user_id SET la.agency_id = u.agency_id;

-- ---------------------------------------------------------------- unique keys become per agency
ALTER TABLE clients          DROP INDEX uk_clients_name,            ADD CONSTRAINT uk_clients_name UNIQUE (agency_id, name);
ALTER TABLE pipeline_stages  DROP INDEX uk_pipeline_stages_name,    ADD CONSTRAINT uk_pipeline_stages_name UNIQUE (agency_id, name);
ALTER TABLE activity_rules   DROP INDEX uk_activity_rules_type,     ADD CONSTRAINT uk_activity_rules_type UNIQUE (agency_id, activity_type);
ALTER TABLE plans            DROP INDEX uk_plans_name,              ADD CONSTRAINT uk_plans_name UNIQUE (agency_id, name);
ALTER TABLE addons           DROP INDEX uk_addons_name,             ADD CONSTRAINT uk_addons_name UNIQUE (agency_id, name);
ALTER TABLE invoice_sequences DROP INDEX uk_invoice_sequences,      ADD CONSTRAINT uk_invoice_sequences UNIQUE (agency_id, doc_type, fy_label);
ALTER TABLE invoices         DROP INDEX uk_invoices_number,         ADD CONSTRAINT uk_invoices_number UNIQUE (agency_id, number);
ALTER TABLE settings         DROP INDEX uk_settings_key,            ADD CONSTRAINT uk_settings_key UNIQUE (agency_id, section, setting_key);
ALTER TABLE notification_prefs DROP INDEX uk_notification_prefs_type, ADD CONSTRAINT uk_notification_prefs_type UNIQUE (agency_id, type);

-- one audit hash chain per agency
ALTER TABLE audit_logs       DROP INDEX uk_audit_prev_hash,         ADD CONSTRAINT uk_audit_prev_hash UNIQUE (agency_id, prev_hash);
ALTER TABLE audit_logs       DROP INDEX uk_audit_hash,              ADD CONSTRAINT uk_audit_hash UNIQUE (agency_id, hash);
