-- V20: images live in the database (LONGBLOB), each blob in its own table, never in the list tables.
-- Needs MySQL max_allowed_packet of at least 64M (the default 4M/16M is too small for a 5 MB image plus overhead).
-- Videos, documents and SVG stay on the file storage provider.

-- Images that are stored in the database have no file path.
ALTER TABLE media_files
    MODIFY stored_path VARCHAR(255) NULL,
    ADD COLUMN image_in_db TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1 = the bytes are in media_file_data, not on disk';

CREATE TABLE media_file_data (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id         BIGINT       NOT NULL,
    media_file_id     BIGINT       NOT NULL,
    data              LONGBLOB     NOT NULL,
    thumbnail         LONGBLOB     NULL,
    content_type      VARCHAR(100) NOT NULL,
    thumb_content_type VARCHAR(100) NULL,
    size_bytes        BIGINT       NOT NULL,
    width             INT          NULL,
    height            INT          NULL,
    sha256            CHAR(64)     NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    created_by        BIGINT       NULL,
    updated_by        BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_media_file_data_file UNIQUE (media_file_id),
    KEY idx_media_file_data_agency (agency_id),
    CONSTRAINT fk_media_file_data_agency FOREIGN KEY (agency_id) REFERENCES agencies (id),
    CONSTRAINT fk_media_file_data_file FOREIGN KEY (media_file_id) REFERENCES media_files (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE agency_logo (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id         BIGINT       NOT NULL,
    data              LONGBLOB     NOT NULL,
    thumbnail         LONGBLOB     NULL,
    content_type      VARCHAR(100) NOT NULL,
    thumb_content_type VARCHAR(100) NULL,
    size_bytes        BIGINT       NOT NULL,
    width             INT          NULL,
    height            INT          NULL,
    sha256            CHAR(64)     NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    created_by        BIGINT       NULL,
    updated_by        BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_agency_logo_agency UNIQUE (agency_id),
    CONSTRAINT fk_agency_logo_agency FOREIGN KEY (agency_id) REFERENCES agencies (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE client_logo (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id         BIGINT       NOT NULL,
    client_id         BIGINT       NOT NULL,
    data              LONGBLOB     NOT NULL,
    thumbnail         LONGBLOB     NULL,
    content_type      VARCHAR(100) NOT NULL,
    thumb_content_type VARCHAR(100) NULL,
    size_bytes        BIGINT       NOT NULL,
    width             INT          NULL,
    height            INT          NULL,
    sha256            CHAR(64)     NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    created_by        BIGINT       NULL,
    updated_by        BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_client_logo_client UNIQUE (client_id),
    KEY idx_client_logo_agency (agency_id),
    CONSTRAINT fk_client_logo_agency FOREIGN KEY (agency_id) REFERENCES agencies (id),
    CONSTRAINT fk_client_logo_client FOREIGN KEY (client_id) REFERENCES clients (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE user_avatar (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    agency_id         BIGINT       NOT NULL,
    user_id           BIGINT       NOT NULL,
    data              LONGBLOB     NOT NULL,
    thumbnail         LONGBLOB     NULL,
    content_type      VARCHAR(100) NOT NULL,
    thumb_content_type VARCHAR(100) NULL,
    size_bytes        BIGINT       NOT NULL,
    width             INT          NULL,
    height            INT          NULL,
    sha256            CHAR(64)     NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    created_by        BIGINT       NULL,
    updated_by        BIGINT       NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_avatar_user UNIQUE (user_id),
    KEY idx_user_avatar_agency (agency_id),
    CONSTRAINT fk_user_avatar_agency FOREIGN KEY (agency_id) REFERENCES agencies (id),
    CONSTRAINT fk_user_avatar_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
