package com.DM.CRM.entity;

import com.DM.CRM.base.BaseEntity;
import com.DM.CRM.enums.AgencyStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * One agency (tenant) that uses the platform. Replaces the old app.agency.* properties.
 * Not a TenantEntity: it IS the tenant. platformOwner = true marks the built-in platform workspace
 * that holds the Super Admin users (never billed, never visited by scheduler jobs).
 */
@Entity
@Table(name = "agencies")
public class Agency extends BaseEntity {

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "slug", nullable = false, length = 63)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AgencyStatus status;

    @Column(name = "platform_owner", nullable = false)
    private boolean platformOwner;

    @Column(name = "country", length = 2)
    private String country;

    @Column(name = "default_currency", nullable = false, length = 3)
    private String defaultCurrency;

    @Column(name = "timezone", nullable = false, length = 60)
    private String timezone;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "tax_id", length = 30)
    private String taxId;

    @Column(name = "state", length = 80)
    private String state;

    @Column(name = "email", length = 190)
    private String email;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "account_name", length = 120)
    private String accountName;

    @Column(name = "account_number", length = 40)
    private String accountNumber;

    @Column(name = "ifsc", length = 20)
    private String ifsc;

    @Column(name = "upi_id", length = 80)
    private String upiId;

    public Agency() {
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }

    public AgencyStatus getStatus() { return status; }
    public void setStatus(AgencyStatus status) { this.status = status; }

    public boolean isPlatformOwner() { return platformOwner; }
    public void setPlatformOwner(boolean platformOwner) { this.platformOwner = platformOwner; }

    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }

    public String getDefaultCurrency() { return defaultCurrency; }
    public void setDefaultCurrency(String defaultCurrency) { this.defaultCurrency = defaultCurrency; }

    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getTaxId() { return taxId; }
    public void setTaxId(String taxId) { this.taxId = taxId; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }

    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }

    public String getIfsc() { return ifsc; }
    public void setIfsc(String ifsc) { this.ifsc = ifsc; }

    public String getUpiId() { return upiId; }
    public void setUpiId(String upiId) { this.upiId = upiId; }
}
