package com.DM.CRM.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** The logo of one client. */
@Entity
@Table(name = "client_logo")
public class ClientLogo extends ImageBlob {

    @Column(name = "client_id", nullable = false, updatable = false)
    private Long clientId;

    public ClientLogo() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
}
