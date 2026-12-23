package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.Lob;
import jakarta.persistence.MappedSuperclass;

/**
 * Columns shared by every image table: the bytes (LONGBLOB) and what we know about them.
 * One image per table row and one table per kind of owner (media file, client, user, agency), so list queries on the
 * normal tables never touch these bytes. The API shows only a URL, never bytes.
 */
@MappedSuperclass
public abstract class ImageBlob extends TenantEntity {

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "data", nullable = false, columnDefinition = "LONGBLOB")
    private byte[] data;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "thumbnail", columnDefinition = "LONGBLOB")
    private byte[] thumbnail;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "thumb_content_type", length = 100)
    private String thumbContentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "width")
    private Integer width;

    @Column(name = "height")
    private Integer height;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }

    public byte[] getThumbnail() { return thumbnail; }
    public void setThumbnail(byte[] thumbnail) { this.thumbnail = thumbnail; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public String getThumbContentType() { return thumbContentType; }
    public void setThumbContentType(String thumbContentType) { this.thumbContentType = thumbContentType; }

    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }

    public Integer getWidth() { return width; }
    public void setWidth(Integer width) { this.width = width; }

    public Integer getHeight() { return height; }
    public void setHeight(Integer height) { this.height = height; }

    public String getSha256() { return sha256; }
    public void setSha256(String sha256) { this.sha256 = sha256; }

    /** Copies everything from a processed upload. */
    public void apply(com.DM.CRM.dto.responseDto.ProcessedImage image) {
        this.data = image.data();
        this.thumbnail = image.thumbnail();
        this.contentType = image.contentType();
        this.thumbContentType = image.thumbContentType();
        this.sizeBytes = image.sizeBytes();
        this.width = image.width();
        this.height = image.height();
        this.sha256 = image.sha256();
    }
}
