package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** One change to a client, as shown on the History screen. Rows are only added, never edited. */
@Entity
@Table(name = "client_history")
public class ClientHistory extends TenantEntity {

    @Column(name = "client_id", nullable = false, updatable = false)
    private Long clientId;

    @Column(name = "client_name", nullable = false, length = 150, updatable = false)
    private String clientName;

    @Column(name = "action", nullable = false, length = 30, updatable = false)
    private String action;

    @Column(name = "detail", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String detail;

    @Column(name = "actor_name", nullable = false, length = 120, updatable = false)
    private String actorName;

    public ClientHistory() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public String getClientName() { return clientName; }
    public void setClientName(String clientName) { this.clientName = clientName; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }

    public String getActorName() { return actorName; }
    public void setActorName(String actorName) { this.actorName = actorName; }
}