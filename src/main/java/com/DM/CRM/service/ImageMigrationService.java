package com.DM.CRM.service;

/** One-time job: copies pictures that are on disk into the database (media_file_data). Safe to run again. */
public interface ImageMigrationService {

    /**
     * Visits every agency, copies each disk picture (PNG, JPEG, GIF, WEBP within the image limit) into the database and
     * marks the row. Pictures that fail the image rules stay on disk and are listed in the log.
     * When deleteDiskFiles is true, the disk file is removed after its copy is saved.
     * Returns a short summary.
     */
    String migrateAll(boolean deleteDiskFiles);
}
