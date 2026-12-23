package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.enums.AuditCategory;
import com.DM.CRM.provider.FileStorageProvider;
import com.DM.CRM.service.AuditService;
import com.DM.CRM.service.BackupService;
import com.DM.CRM.util.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

/**
 * Step 19: nightly backup with mysqldump, compressed on the fly (the plain SQL never touches the disk).
 * Needs the mysqldump program on the server (it comes with the MySQL client package) and app.backup.enabled=true.
 * The database password goes to mysqldump through the MYSQL_PWD environment variable, not on the command line,
 * so it does not show in the process list. Every argument comes from configuration, never from a user.
 * The file name has the date, so a second run on the same day replaces the first one.
 * Old files are deleted after keep-days. The backup folder must NOT be inside the web folder.
 */
@Service
public class BackupServiceImpl implements BackupService {

    private static final Logger LOG = LoggerFactory.getLogger(BackupServiceImpl.class);
    private static final Pattern JDBC_URL = Pattern.compile("^jdbc:mysql://([^:/?]+)(?::(\\d+))?/([^?]+).*$");
    private static final String PREFIX = "backup-";
    private static final String SUFFIX = ".sql.gz";
    private static final int TIMEOUT_MINUTES = 20;

    private final FileStorageProvider storage;
    private final AuditService auditService;
    private final boolean enabled;
    private final Path folder;
    private final int keepDays;
    private final String mysqldump;
    private final boolean copyToStorage;
    private final String jdbcUrl;
    private final String user;
    private final String password;

    public BackupServiceImpl(FileStorageProvider storage,
                             AuditService auditService,
                             @Value("${app.backup.enabled:false}") boolean enabled,
                             @Value("${app.backup.path:/var/agency-crm/backups}") String path,
                             @Value("${app.backup.keep-days:14}") int keepDays,
                             @Value("${app.backup.mysqldump:mysqldump}") String mysqldump,
                             @Value("${app.backup.copy-to-storage:false}") boolean copyToStorage,
                             @Value("${spring.datasource.url:}") String jdbcUrl,
                             @Value("${spring.datasource.username:}") String user,
                             @Value("${spring.datasource.password:}") String password) {
        this.storage = storage;
        this.auditService = auditService;
        this.enabled = enabled;
        this.folder = Paths.get(path).toAbsolutePath().normalize();
        this.keepDays = Math.max(keepDays, 1);
        this.mysqldump = mysqldump;
        this.copyToStorage = copyToStorage;
        this.jdbcUrl = jdbcUrl;
        this.user = user;
        this.password = password;
    }

    @Override
    public String backup() {
        if (!enabled) {
            return "Backup is switched off (app.backup.enabled=false)";
        }
        Matcher url = JDBC_URL.matcher(jdbcUrl);
        if (!url.matches()) {
            throw new IllegalStateException("spring.datasource.url is not a jdbc:mysql:// address, backup cannot start");
        }
        LocalDate today = DateTimeUtil.today();
        String name = PREFIX + today + SUFFIX;
        Path target = folder.resolve(name);
        Path errors = folder.resolve(PREFIX + today + ".err");
        try {
            Files.createDirectories(folder);
            dump(url.group(1), url.group(2) == null ? "3306" : url.group(2), url.group(3), target, errors);
            long size = Files.size(target);
            if (size < 100) {
                throw new IllegalStateException("The backup file is empty");
            }
            if (copyToStorage) {
                try (InputStream in = Files.newInputStream(target)) {
                    storage.save("backups/" + name, in);
                }
            }
            int removed = deleteOld(today);
            auditService.record(AuditCategory.SETTINGS, null, null,
                    "Database backup created: " + name + " (" + (size / 1024) + " KB)");
            return name + " " + (size / 1024) + " KB" + (copyToStorage ? ", copied to storage" : "") + ", old files removed " + removed;
        } catch (IOException ex) {
            deleteQuietly(target);
            throw new IllegalStateException("Backup failed: " + ex.getMessage(), ex);
        } finally {
            deleteQuietly(errors);
        }
    }

    // ------------------------------------------------------------------ helpers

    private void dump(String host, String port, String database, Path target, Path errors) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(mysqldump, "--single-transaction", "--routines", "--triggers",
                "--no-tablespaces", "--default-character-set=utf8mb4", "-h", host, "-P", port, "-u", user, database);
        builder.environment().put("MYSQL_PWD", password);
        builder.redirectError(errors.toFile());
        Process process = builder.start();
        try (InputStream in = process.getInputStream();
             OutputStream out = new GZIPOutputStream(Files.newOutputStream(target))) {
            in.transferTo(out);
        } catch (IOException ex) {
            process.destroyForcibly();
            throw ex;
        }
        try {
            if (!process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                process.destroyForcibly();
                deleteQuietly(target);
                throw new IllegalStateException("mysqldump took longer than " + TIMEOUT_MINUTES + " minutes and was stopped");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            deleteQuietly(target);
            throw new IllegalStateException("Backup was interrupted");
        }
        if (process.exitValue() != 0) {
            String reason = firstLine(errors);
            deleteQuietly(target);
            throw new IllegalStateException("mysqldump failed (exit " + process.exitValue() + "): " + reason);
        }
    }

    /** Deletes backup files older than keep-days (disk and, if used, storage). Returns how many files were removed. */
    private int deleteOld(LocalDate today) throws IOException {
        int removed = 0;
        FileTime limit = FileTime.from(Instant.now().minus(keepDays, ChronoUnit.DAYS));
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, PREFIX + "*" + SUFFIX)) {
            for (Path file : files) {
                if (Files.getLastModifiedTime(file).compareTo(limit) < 0) {
                    Files.deleteIfExists(file);
                    removed++;
                }
            }
        }
        if (copyToStorage) {
            try {
                storage.delete("backups/" + PREFIX + today.minusDays(keepDays) + SUFFIX);
            } catch (RuntimeException ex) {
                LOG.debug("Old backup in storage was not there: {}", ex.getMessage());
            }
        }
        return removed;
    }

    private String firstLine(Path file) {
        try {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).trim();
            String line = text.isEmpty() ? "no message" : text.split("\\R", 2)[0];
            return line.length() > 200 ? line.substring(0, 200) : line;
        } catch (IOException ex) {
            return "no message";
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ex) {
            LOG.debug("Could not delete {}", file);
        }
    }
}
