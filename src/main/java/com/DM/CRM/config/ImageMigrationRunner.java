package com.DM.CRM.config;

import com.DM.CRM.service.ImageMigrationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Runs the disk-to-database picture copy once at start-up, only when app.image.migrate-on-start=true.
 * Switch it on, start the app, check the log, switch it off again. Add app.image.migrate-delete-disk=true to
 * remove the disk files after each copy (do this only after a backup).
 */
@Component
@ConditionalOnProperty(name = "app.image.migrate-on-start", havingValue = "true")
public class ImageMigrationRunner implements ApplicationRunner {

    private final ImageMigrationService migrationService;
    private final boolean deleteDiskFiles;

    public ImageMigrationRunner(ImageMigrationService migrationService,
                                @Value("${app.image.migrate-delete-disk:false}") boolean deleteDiskFiles) {
        this.migrationService = migrationService;
        this.deleteDiskFiles = deleteDiskFiles;
    }

    @Override
    public void run(ApplicationArguments args) {
        migrationService.migrateAll(deleteDiskFiles);
    }
}
