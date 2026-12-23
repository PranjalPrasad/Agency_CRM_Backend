package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.MediaType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * One uploaded file of a client. Pictures (PNG, JPEG, WEBP, GIF) are in media_file_data; everything else is in
 * file storage and this row keeps the storage keys.
 * createdBy (from BaseEntity) is the user who uploaded the file.
 */
@Entity
@Table(name = "media_files")
public class MediaFile extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "folder_id")
    private Long folderId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    /** Disk or storage key. Null for pictures stored in the database (imageInDb). */
    @Column(name = "stored_path", length = 255)
    private String storedPath;

    /** True when the bytes are in media_file_data (PNG, JPEG, WEBP, GIF). */
    @Column(name = "image_in_db", nullable = false)
    private boolean imageInDb;

    @Column(name = "thumb_path", length = 255)
    private String thumbPath;

    @Enumerated(EnumType.STRING)
    @Column(name = "media_type", nullable = false, length = 20)
    private MediaType mediaType;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "width")
    private Integer width;

    @Column(name = "height")
    private Integer height;

    @Column(name = "tags", length = 500)
    private String tags;

    public MediaFile() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getFolderId() { return folderId; }
    public void setFolderId(Long folderId) { this.folderId = folderId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getStoredPath() { return storedPath; }
    public void setStoredPath(String storedPath) { this.storedPath = storedPath; }

    public String getThumbPath() { return thumbPath; }
    public void setThumbPath(String thumbPath) { this.thumbPath = thumbPath; }

    public boolean isImageInDb() { return imageInDb; }
    public void setImageInDb(boolean imageInDb) { this.imageInDb = imageInDb; }

    /** A small picture has no separate thumbnail: the original is served as its thumbnail. */
    public boolean hasThumbnail() { return imageInDb || thumbPath != null; }

    public MediaType getMediaType() { return mediaType; }
    public void setMediaType(MediaType mediaType) { this.mediaType = mediaType; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

    public Integer getWidth() { return width; }
    public void setWidth(Integer width) { this.width = width; }

    public Integer getHeight() { return height; }
    public void setHeight(Integer height) { this.height = height; }

    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
}
