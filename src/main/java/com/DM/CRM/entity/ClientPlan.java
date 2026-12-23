package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The plan of one client for one period. A plan change closes the old row and starts a new one.
 */
@Entity
@Table(name = "client_plans")
public class ClientPlan extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "custom_monthly_price", precision = 12, scale = 2)
    private BigDecimal customMonthlyPrice;

    @Column(name = "discount_percent", precision = 5, scale = 2)
    private BigDecimal discountPercent;

    @Column(name = "waive_setup_fee", nullable = false)
    private boolean waiveSetupFee;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "notes", length = 500)
    private String notes;

    public ClientPlan() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getPlanId() { return planId; }
    public void setPlanId(Long planId) { this.planId = planId; }

    public BigDecimal getCustomMonthlyPrice() { return customMonthlyPrice; }
    public void setCustomMonthlyPrice(BigDecimal customMonthlyPrice) { this.customMonthlyPrice = customMonthlyPrice; }

    public BigDecimal getDiscountPercent() { return discountPercent; }
    public void setDiscountPercent(BigDecimal discountPercent) { this.discountPercent = discountPercent; }

    public boolean isWaiveSetupFee() { return waiveSetupFee; }
    public void setWaiveSetupFee(boolean waiveSetupFee) { this.waiveSetupFee = waiveSetupFee; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }

    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
