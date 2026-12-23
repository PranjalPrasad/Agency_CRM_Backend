package com.DM.CRM.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The thread-local agency and the answer Hibernate gets from it. Needs no database. */
class TenantContextTest {

    @AfterEach
    void clean() {
        TenantContext.clear();
    }

    @Test
    void withoutAgencyHibernateGetsTheNoTenantValueSoNothingMatches() {
        assertThat(TenantContext.hasAgency()).isFalse();
        assertThat(new HibernateTenantResolver().resolveCurrentTenantIdentifier()).isEqualTo(TenantContext.NO_TENANT);
        assertThat(TenantContext.NO_TENANT).isNegative();
    }

    @Test
    void requireAgencyIdFailsWhenNoneIsSet() {
        assertThatThrownBy(TenantContext::requireAgencyId).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void setAgencyIsSeenByTheResolverAndZoneIsKept() {
        ZoneId kolkata = ZoneId.of("Asia/Kolkata");
        TenantContext.set(7L, kolkata);

        assertThat(TenantContext.requireAgencyId()).isEqualTo(7L);
        assertThat(TenantContext.zone()).isEqualTo(kolkata);
        assertThat(new HibernateTenantResolver().resolveCurrentTenantIdentifier()).isEqualTo(7L);
    }

    @Test
    void zoneIsUtcWhenNoAgencyIsSet() {
        assertThat(TenantContext.zone()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void callAsRunsAsTheOtherAgencyAndPutsTheFirstOneBack() {
        TenantContext.set(1L, ZoneOffset.UTC);

        Long inside = TenantContext.callAs(2L, ZoneId.of("Europe/London"), TenantContext::requireAgencyId);

        assertThat(inside).isEqualTo(2L);
        assertThat(TenantContext.requireAgencyId()).isEqualTo(1L);
    }

    @Test
    void callAsClearsAgainWhenThereWasNoAgencyBefore() {
        TenantContext.runAs(5L, ZoneOffset.UTC, () -> assertThat(TenantContext.hasAgency()).isTrue());

        assertThat(TenantContext.hasAgency()).isFalse();
    }

    @Test
    void callAsPutsTheAgencyBackEvenWhenTheWorkFails() {
        TenantContext.set(1L, ZoneOffset.UTC);

        assertThatThrownBy(() -> TenantContext.runAs(2L, ZoneOffset.UTC, () -> {
            throw new IllegalArgumentException("boom");
        })).isInstanceOf(IllegalArgumentException.class);

        assertThat(TenantContext.requireAgencyId()).isEqualTo(1L);
    }
}
