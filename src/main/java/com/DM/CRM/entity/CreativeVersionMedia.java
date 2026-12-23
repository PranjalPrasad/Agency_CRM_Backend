package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Link between a creative version and a media file. sortOrder is the slide order of a carousel.
 */
@Entity
@Table(name = "creative_version_media")
public class CreativeVersionMedia extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "creative_version_id", nullable = false)
    private Long creativeVersionId;

    @Column(name = "media_file_id", nullable = false)
    private Long mediaFileId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public CreativeVersionMedia() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCreativeVersionId() { return creativeVersionId; }
    public void setCreativeVersionId(Long creativeVersionId) { this.creativeVersionId = creativeVersionId; }

    public Long getMediaFileId() { return mediaFileId; }
    public void setMediaFileId(Long mediaFileId) { this.mediaFileId = mediaFileId; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}