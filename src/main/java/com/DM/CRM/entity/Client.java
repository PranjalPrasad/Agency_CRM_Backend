package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.EntityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * One business client of the agency. Every other client-owned table points here with client_id.
 */
@Entity
@Table(name = "clients")
public class Client extends TenantEntity {

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "industry", length = 80)
    private String industry;

    @Column(name = "contact_name", length = 120)
    private String contactName;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "email", length = 190)
    private String email;

    @Column(name = "website", length = 190)
    private String website;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "city", length = 80)
    private String city;

    @Column(name = "state", length = 80)
    private String state;

    @Column(name = "service_scope", length = 255)
    private String serviceScope;

    @Column(name = "payment_method", length = 60)
    private String paymentMethod;

    @Column(name = "manager_user_id")
    private Long managerUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EntityStatus status;

    @Column(name = "client_since")
    private LocalDate clientSince;

    @Column(name = "country", length = 2)
    private String country;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "time_zone", length = 60)
    private String timeZone;

    @Column(name = "business_type", length = 80)
    private String businessType;

    @Column(name = "project_start")
    private LocalDate startDate;

    @Column(name = "project_end")
    private LocalDate endDate;

    @Column(name = "package_link", length = 500)
    private String packageLink;

    @Column(name = "package_name", length = 60)
    private String plan;

    @Column(name = "tax_id", length = 40)
    private String taxId;

    public Client() {
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }

    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }

    public String getGstin() { return gstin; }
    public void setGstin(String gstin) { this.gstin = gstin; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getServiceScope() { return serviceScope; }
    public void setServiceScope(String serviceScope) { this.serviceScope = serviceScope; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public Long getManagerUserId() { return managerUserId; }
    public void setManagerUserId(Long managerUserId) { this.managerUserId = managerUserId; }

    public EntityStatus getStatus() { return status; }
    public void setStatus(EntityStatus status) { this.status = status; }

    public LocalDate getClientSince() { return clientSince; }
    public void setClientSince(LocalDate clientSince) { this.clientSince = clientSince; }

    public String getCountry() { return country; }
    public void setCountry(String country) { this.country = country; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public String getTimeZone() { return timeZone; }
    public void setTimeZone(String timeZone) { this.timeZone = timeZone; }

    public String getBusinessType() { return businessType; }
    public void setBusinessType(String businessType) { this.businessType = businessType; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public String getPackageLink() { return packageLink; }
    public void setPackageLink(String packageLink) { this.packageLink = packageLink; }

    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }

    public String getTaxId() { return taxId; }
    public void setTaxId(String taxId) { this.taxId = taxId; }
}