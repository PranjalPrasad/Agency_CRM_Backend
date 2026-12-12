package com.DM.CRM.service;

/**
 * Step 19: nightly database backup with mysqldump. Called by BackupJob. Off unless app.backup.enabled=true.
 */
public interface BackupService {

    /** Writes backup-YYYY-MM-DD.sql.gz, optionally copies it to file storage, deletes backups older than keep-days. Throws if it fails. */
    String backup();
}
