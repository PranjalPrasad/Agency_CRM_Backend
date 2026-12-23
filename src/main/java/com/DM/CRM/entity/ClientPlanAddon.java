package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A monthly add-on (with quantity) of one client plan row.
 */
@Entity
@Table(name = "client_plan_addons")
public class ClientPlanAddon extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "client_plan_id", nullable = false)
    private Long clientPlanId;

    @Column(name = "addon_id", nullable = false)
    private Long addonId;

    @Column(name = "quantity", nullable = false)
    private int quantity;

    public ClientPlanAddon() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getClientPlanId() { return clientPlanId; }
    public void setClientPlanId(Long clientPlanId) { this.clientPlanId = clientPlanId; }

    public Long getAddonId() { return addonId; }
    public void setAddonId(Long addonId) { this.addonId = addonId; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
}
