package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * One side of an experiment (A, B...) with its results.
 */
@Entity
@Table(name = "experiment_variants")
public class ExperimentVariant extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "experiment_id", nullable = false)
    private Long experimentId;

    @Column(name = "label", nullable = false, length = 60)
    private String label;

    @Column(name = "creative_id")
    private Long creativeId;

    @Column(name = "spend", nullable = false, precision = 12, scale = 2)
    private BigDecimal spend;

    @Column(name = "impressions", nullable = false)
    private long impressions;

    @Column(name = "clicks", nullable = false)
    private long clicks;

    @Column(name = "leads", nullable = false)
    private long leads;

    @Column(name = "conversions", nullable = false)
    private long conversions;

    public ExperimentVariant() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getExperimentId() { return experimentId; }
    public void setExperimentId(Long experimentId) { this.experimentId = experimentId; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public Long getCreativeId() { return creativeId; }
    public void setCreativeId(Long creativeId) { this.creativeId = creativeId; }

    public BigDecimal getSpend() { return spend; }
    public void setSpend(BigDecimal spend) { this.spend = spend; }

    public long getImpressions() { return impressions; }
    public void setImpressions(long impressions) { this.impressions = impressions; }

    public long getClicks() { return clicks; }
    public void setClicks(long clicks) { this.clicks = clicks; }

    public long getLeads() { return leads; }
    public void setLeads(long leads) { this.leads = leads; }

    public long getConversions() { return conversions; }
    public void setConversions(long conversions) { this.conversions = conversions; }
}
