package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Links one Meta lead form to a campaign and to the staff user who follows up the leads.
 */
@Entity
@Table(name = "meta_form_links")
public class MetaFormLink extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "connection_id", nullable = false)
    private Long connectionId;

    @Column(name = "form_id", nullable = false, length = 60)
    private String formId;

    @Column(name = "form_name", length = 150)
    private String formName;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "owner_user_id", nullable = false)
    private Long ownerUserId;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "leads_count", nullable = false)
    private int leadsCount;

    @Column(name = "last_lead_at")
    private Instant lastLeadAt;

    public MetaFormLink() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getConnectionId() { return connectionId; }
    public void setConnectionId(Long connectionId) { this.connectionId = connectionId; }

    public String getFormId() { return formId; }
    public void setFormId(String formId) { this.formId = formId; }

    public String getFormName() { return formName; }
    public void setFormName(String formName) { this.formName = formName; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public Long getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(Long ownerUserId) { this.ownerUserId = ownerUserId; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public int getLeadsCount() { return leadsCount; }
    public void setLeadsCount(int leadsCount) { this.leadsCount = leadsCount; }

    public Instant getLastLeadAt() { return lastLeadAt; }
    public void setLastLeadAt(Instant lastLeadAt) { this.lastLeadAt = lastLeadAt; }
}
