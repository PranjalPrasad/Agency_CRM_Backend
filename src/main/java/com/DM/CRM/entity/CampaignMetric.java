package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Daily numbers of one campaign. source is MANUAL (typed in) or SYNC (daily job).
 */
@Entity
@Table(name = "campaign_metrics")
public class CampaignMetric extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "campaign_id", nullable = false)
    private Long campaignId;

    @Column(name = "metric_date", nullable = false)
    private LocalDate metricDate;

    @Column(name = "spend", nullable = false, precision = 12, scale = 2)
    private BigDecimal spend;

    @Column(name = "impressions", nullable = false)
    private long impressions;

    @Column(name = "reach", nullable = false)
    private long reach;

    @Column(name = "clicks", nullable = false)
    private long clicks;

    @Column(name = "leads", nullable = false)
    private long leads;

    @Column(name = "conversions", nullable = false)
    private long conversions;

    @Column(name = "source", nullable = false, length = 20)
    private String source;

    public CampaignMetric() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public LocalDate getMetricDate() { return metricDate; }
    public void setMetricDate(LocalDate metricDate) { this.metricDate = metricDate; }

    public BigDecimal getSpend() { return spend; }
    public void setSpend(BigDecimal spend) { this.spend = spend; }

    public long getImpressions() { return impressions; }
    public void setImpressions(long impressions) { this.impressions = impressions; }

    public long getReach() { return reach; }
    public void setReach(long reach) { this.reach = reach; }

    public long getClicks() { return clicks; }
    public void setClicks(long clicks) { this.clicks = clicks; }

    public long getLeads() { return leads; }
    public void setLeads(long leads) { this.leads = leads; }

    public long getConversions() { return conversions; }
    public void setConversions(long conversions) { this.conversions = conversions; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
}
