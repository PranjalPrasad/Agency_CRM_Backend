package com.DM.CRM.util;

import com.DM.CRM.tenant.TenantContext;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Date helpers. "Today" is the real date in the time zone of the agency of the current request or job
 * (TenantContext). Outside any agency (for example the platform backup job) it is the UTC date.
 */
public final class DateTimeUtil {

    private DateTimeUtil() {
    }

    /** Time zone of the current agency. */
    public static ZoneId zone() {
        return TenantContext.zone();
    }

    public static LocalDate today() {
        return LocalDate.now(zone());
    }

    public static Instant now() {
        return Instant.now();
    }

    public static LocalDate toLocalDate(Instant instant) {
        return instant == null ? null : instant.atZone(zone()).toLocalDate();
    }

    public static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(zone()).toInstant();
    }

    /** Days from 'from' to 'to'. Negative when 'to' is before 'from'. */
    public static long daysBetween(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }

    public static boolean isPast(LocalDate date) {
        return date != null && date.isBefore(today());
    }
}
