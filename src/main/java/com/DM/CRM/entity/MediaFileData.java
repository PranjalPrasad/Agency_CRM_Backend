package com.DM.CRM.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** The bytes of one media library image (media_files.image_in_db = 1). */
@Entity
@Table(name = "media_file_data")
public class MediaFileData extends ImageBlob {

    @Column(name = "media_file_id", nullable = false, updatable = false)
    private Long mediaFileId;

    public MediaFileData() {
    }

    public Long getMediaFileId() { return mediaFileId; }
    public void setMediaFileId(Long mediaFileId) { this.mediaFileId = mediaFileId; }
}
