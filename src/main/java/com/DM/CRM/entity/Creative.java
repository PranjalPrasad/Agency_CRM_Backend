package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.CreativeFormat;
import com.DM.CRM.enums.CreativeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * An ad creative (image, video or carousel) of one client.
 * Only approved creatives may go live. Status changes happen ONLY in CreativeService and PriceChangedListener,
 * so history, audit and notifications never get skipped.
 */
@Entity
@Table(name = "creatives")
public class Creative extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 20)
    private CreativeFormat format;

    @Column(name = "current_version", nullable = false)
    private int currentVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private CreativeStatus status;

    @Column(name = "offer", length = 200)
    private String offer;

    @Column(name = "caption", length = 500)
    private String caption;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    @Column(name = "outdated_reason", length = 500)
    private String outdatedReason;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "decided_by_name", length = 150)
    private String decidedByName;

    @Column(name = "decided_at")
    private Instant decidedAt;

    public Creative() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public CreativeFormat getFormat() { return format; }
    public void setFormat(CreativeFormat format) { this.format = format; }

    public int getCurrentVersion() { return currentVersion; }
    public void setCurrentVersion(int currentVersion) { this.currentVersion = currentVersion; }

    public CreativeStatus getStatus() { return status; }
    public void setStatus(CreativeStatus status) { this.status = status; }

    public String getOffer() { return offer; }
    public void setOffer(String offer) { this.offer = offer; }

    public String getCaption() { return caption; }
    public void setCaption(String caption) { this.caption = caption; }

    public String getLinkUrl() { return linkUrl; }
    public void setLinkUrl(String linkUrl) { this.linkUrl = linkUrl; }

    public String getOutdatedReason() { return outdatedReason; }
    public void setOutdatedReason(String outdatedReason) { this.outdatedReason = outdatedReason; }

    public Instant getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(Instant submittedAt) { this.submittedAt = submittedAt; }

    public String getDecidedByName() { return decidedByName; }
    public void setDecidedByName(String decidedByName) { this.decidedByName = decidedByName; }

    public Instant getDecidedAt() { return decidedAt; }
    public void setDecidedAt(Instant decidedAt) { this.decidedAt = decidedAt; }
}