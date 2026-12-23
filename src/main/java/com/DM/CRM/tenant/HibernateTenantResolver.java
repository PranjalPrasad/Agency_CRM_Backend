package com.DM.CRM.tenant;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

/**
 * Tells Hibernate which agency_id to use for @TenantId columns. Registered by class name in application.properties
 * (spring.jpa.properties.hibernate.tenant_identifier_resolver), so Hibernate creates it itself: no Spring beans here.
 */
public class HibernateTenantResolver implements CurrentTenantIdentifierResolver<Long> {

    @Override
    public Long resolveCurrentTenantIdentifier() {
        Long id = TenantContext.agencyIdOrNull();
        return id != null ? id : TenantContext.NO_TENANT;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
