package com.DM.CRM.base;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.TenantId;

/**
 * Base of every table that belongs to one agency. Hibernate adds "agency_id = current agency" to every query on
 * these entities and fills agency_id on insert. Nobody sets it by hand.
 * Not used by: Agency itself, LoginAttempt, MfaSecret, RefreshToken (they are looked up before an agency is known).
 */
@MappedSuperclass
public abstract class TenantEntity extends BaseEntity {

    @TenantId
    @Column(name = "agency_id", nullable = false, updatable = false)
    private Long agencyId;

    public Long getAgencyId() {
        return agencyId;
    }
}
