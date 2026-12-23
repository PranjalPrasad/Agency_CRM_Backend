package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.IntegrationLogStatus;
import com.DM.CRM.enums.Platform;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One line of the integration log (connect, disconnect, webhook, token problems). Append-only.
 */
@Entity
@Table(name = "integration_logs")
public class IntegrationLog extends TenantEntity {

    @Column(name = "client_id")
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "platform", nullable = false, length = 20)
    private Platform platform;

    @Column(name = "event", nullable = false, length = 60)
    private String event;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private IntegrationLogStatus status;

    @Column(name = "message", length = 500)
    private String message;

    public IntegrationLog() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Platform getPlatform() { return platform; }
    public void setPlatform(Platform platform) { this.platform = platform; }

    public String getEvent() { return event; }
    public void setEvent(String event) { this.event = event; }

    public IntegrationLogStatus getStatus() { return status; }
    public void setStatus(IntegrationLogStatus status) { this.status = status; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}
