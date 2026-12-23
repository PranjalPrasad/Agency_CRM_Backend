package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A folder of one client in the media library. Folders are flat (no parent folder).
 */
@Entity
@Table(name = "media_folders")
public class MediaFolder extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    public MediaFolder() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
