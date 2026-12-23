package com.DM.CRM.entity;
import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * One price change of one product: old value, new value, reason.
 * Who and when = createdBy / createdAt of BaseEntity. Rows are only inserted, never changed.
 */
@Entity
@Table(name = "product_price_history")
public class ProductPriceHistory extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "old_regular_price", precision = 12, scale = 2)
    private BigDecimal oldRegularPrice;

    @Column(name = "old_offer_price", precision = 12, scale = 2)
    private BigDecimal oldOfferPrice;

    @Column(name = "new_regular_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal newRegularPrice;

    @Column(name = "new_offer_price", precision = 12, scale = 2)
    private BigDecimal newOfferPrice;

    @Column(name = "reason", nullable = false, length = 300)
    private String reason;

    public ProductPriceHistory() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }

    public BigDecimal getOldRegularPrice() { return oldRegularPrice; }
    public void setOldRegularPrice(BigDecimal oldRegularPrice) { this.oldRegularPrice = oldRegularPrice; }

    public BigDecimal getOldOfferPrice() { return oldOfferPrice; }
    public void setOldOfferPrice(BigDecimal oldOfferPrice) { this.oldOfferPrice = oldOfferPrice; }

    public BigDecimal getNewRegularPrice() { return newRegularPrice; }
    public void setNewRegularPrice(BigDecimal newRegularPrice) { this.newRegularPrice = newRegularPrice; }

    public BigDecimal getNewOfferPrice() { return newOfferPrice; }
    public void setNewOfferPrice(BigDecimal newOfferPrice) { this.newOfferPrice = newOfferPrice; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
