package com.DM.CRM.tenant;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.function.Supplier;

/**
 * The agency (tenant) of the request or job running on this thread.
 * Filled by JwtAuthFilter (signed-in users), by PublicTenantEntry (login, refresh, reset) and by the scheduler loop.
 * Cleared at the end of every request. Hibernate reads it through HibernateTenantResolver, so every query on a
 * TenantEntity is limited to this agency. With no agency set, the resolver answers NO_TENANT, which matches no row:
 * a forgotten tenant returns nothing instead of leaking another agency's data.
 */
public final class TenantContext {

    /** Matches no agency_id. Used when no agency is known, so queries fail closed. */
    public static final long NO_TENANT = -1L;

    private static final ZoneId DEFAULT_ZONE = ZoneOffset.UTC;

    private record Scope(Long agencyId, ZoneId zone) {
    }

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long agencyId, ZoneId zone) {
        CURRENT.set(new Scope(agencyId, zone == null ? DEFAULT_ZONE : zone));
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static boolean hasAgency() {
        Scope scope = CURRENT.get();
        return scope != null && scope.agencyId() != null;
    }

    public static Long agencyIdOrNull() {
        Scope scope = CURRENT.get();
        return scope == null ? null : scope.agencyId();
    }

    /** For code that must never run without an agency (creating rows, invoice numbers). */
    public static Long requireAgencyId() {
        Long id = agencyIdOrNull();
        if (id == null) {
            throw new IllegalStateException("No agency in context");
        }
        return id;
    }

    /** Time zone of the current agency. UTC when there is none. */
    public static ZoneId zone() {
        Scope scope = CURRENT.get();
        return scope == null ? DEFAULT_ZONE : scope.zone();
    }

    /** Runs the work as another agency, then puts the previous agency back. */
    public static <T> T callAs(Long agencyId, ZoneId zone, Supplier<T> work) {
        Scope previous = CURRENT.get();
        set(agencyId, zone);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static void runAs(Long agencyId, ZoneId zone, Runnable work) {
        callAs(agencyId, zone, () -> {
            work.run();
            return null;
        });
    }
}
