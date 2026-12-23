package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A person at the client's business. clientId is a plain Long (no relationship mapping).
 */
@Entity
@Table(name = "client_contacts")
public class ClientContact extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "designation", length = 80)
    private String designation;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "email", length = 190)
    private String email;

    @Column(name = "is_primary", nullable = false)
    private boolean primaryContact;

    public ClientContact() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public boolean isPrimaryContact() { return primaryContact; }
    public void setPrimaryContact(boolean primaryContact) { this.primaryContact = primaryContact; }
}
