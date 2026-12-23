package com.DM.CRM.entity;
import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * One row = one agency staff member may open one client. (Client users use users.client_id instead.)
 */
@Entity
@Table(name = "user_client_access")
public class UserClientAccess extends TenantEntity {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    public UserClientAccess() {
    }

    public UserClientAccess(Long userId, Long clientId) {
        this.userId = userId;
        this.clientId = clientId;
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }
}
