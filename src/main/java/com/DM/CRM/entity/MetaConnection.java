package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.IntegrationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A Facebook page of a client connected through Meta login.
 */
@Entity
@Table(name = "meta_connections")
public class MetaConnection extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "oauth_token_id", nullable = false)
    private Long oauthTokenId;

    @Column(name = "ad_account_id")
    private Long adAccountId;

    @Column(name = "page_id", nullable = false, length = 60)
    private String pageId;

    @Column(name = "page_name", nullable = false, length = 150)
    private String pageName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private IntegrationStatus status;

    public MetaConnection() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getOauthTokenId() { return oauthTokenId; }
    public void setOauthTokenId(Long oauthTokenId) { this.oauthTokenId = oauthTokenId; }

    public Long getAdAccountId() { return adAccountId; }
    public void setAdAccountId(Long adAccountId) { this.adAccountId = adAccountId; }

    public String getPageId() { return pageId; }
    public void setPageId(String pageId) { this.pageId = pageId; }

    public String getPageName() { return pageName; }
    public void setPageName(String pageName) { this.pageName = pageName; }

    public IntegrationStatus getStatus() { return status; }
    public void setStatus(IntegrationStatus status) { this.status = status; }
}
