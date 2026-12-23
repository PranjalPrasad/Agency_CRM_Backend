package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * One version of a creative: the offer, caption and link as they were, plus the files (creative_version_media).
 */
@Entity
@Table(name = "creative_versions")
public class CreativeVersion extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "creative_id", nullable = false)
    private Long creativeId;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "note", length = 300)
    private String note;

    @Column(name = "offer", length = 200)
    private String offer;

    @Column(name = "caption", length = 500)
    private String caption;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    public CreativeVersion() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCreativeId() { return creativeId; }
    public void setCreativeId(Long creativeId) { this.creativeId = creativeId; }

    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getOffer() { return offer; }
    public void setOffer(String offer) { this.offer = offer; }

    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }

    public String getLinkUrl() { return linkUrl; }
    public void setLinkUrl(String linkUrl) { this.linkUrl = linkUrl; }
}