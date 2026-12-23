package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A lesson the agency learned for a client.
 */
@Entity
@Table(name = "learnings")
public class Learning extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "experiment_id")
    private Long experimentId;

    @Column(name = "text", nullable = false, length = 1000)
    private String text;

    public Learning() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public Long getExperimentId() { return experimentId; }
    public void setExperimentId(Long experimentId) { this.experimentId = experimentId; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}
