package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.repository.AgencyLogoRepository;

import com.DM.CRM.dto.responseDto.AgencyResponse;
import com.DM.CRM.dto.responseDto.PublicAgencyResponse;
import com.DM.CRM.entity.Agency;
import com.DM.CRM.enums.AgencyStatus;
import com.DM.CRM.exception.NotFoundException;
import com.DM.CRM.repository.AgencyRepository;
import com.DM.CRM.service.AgencyService;
import com.DM.CRM.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

@Service
public class AgencyServiceImpl implements AgencyService {

    private final AgencyRepository agencyRepository;
    private final AgencyLogoRepository logoRepository;
    private final String baseDomain;
    private final String defaultSlug;

    public AgencyServiceImpl(AgencyRepository agencyRepository,
                             AgencyLogoRepository logoRepository,
                             @Value("${app.tenancy.base-domain:localhost}") String baseDomain,
                             @Value("${app.tenancy.default-agency-slug:kunash-media}") String defaultSlug) {
        this.agencyRepository = agencyRepository;
        this.logoRepository = logoRepository;
        this.baseDomain = baseDomain.trim().toLowerCase(Locale.ROOT);
        this.defaultSlug = defaultSlug.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public AgencyResponse me() {
        Agency agency = agencyRepository.findById(TenantContext.requireAgencyId())
                .orElseThrow(() -> new NotFoundException("Agency not found"));
        return new AgencyResponse(agency.getId(), agency.getName(), agency.getSlug(), agency.getStatus(),
                agency.getStatus() == AgencyStatus.SUSPENDED, agency.getCountry(), agency.getDefaultCurrency(),
                agency.getTimezone(), logoRepository.count() > 0 ? "/api/agency/logo" : null);
    }

    @Override
    public PublicAgencyResponse byHost(String host) {
        String slug = slugFromHost(host);
        Agency agency = agencyRepository.findBySlug(slug)
                .filter(found -> found.getStatus() != AgencyStatus.CANCELLED && !found.isPlatformOwner())
                .orElseThrow(() -> new NotFoundException("Workspace not found"));
        // the logo table is tenant-filtered, so look inside that agency
        boolean hasLogo = TenantContext.callAs(agency.getId(), zoneOf(agency), () -> logoRepository.count() > 0);
        return new PublicAgencyResponse(agency.getName(), agency.getSlug(),
                hasLogo ? "/api/public/agency-logo" : null, agency.getStatus() == AgencyStatus.SUSPENDED);
    }

    @Override
    public Long publicAgencyIdByHost(String host) {
        return agencyRepository.findBySlug(slugFromHost(host))
                .filter(found -> found.getStatus() != AgencyStatus.CANCELLED && !found.isPlatformOwner())
                .orElseThrow(() -> new NotFoundException("Workspace not found"))
                .getId();
    }

    /** pixel.yourapp.com -> pixel. The bare base domain, localhost and IP addresses use the default agency. */
    String slugFromHost(String host) {
        if (host == null || host.isBlank()) {
            return defaultSlug;
        }
        String clean = host.trim().toLowerCase(Locale.ROOT);
        int colon = clean.indexOf(':');
        if (colon >= 0) {
            clean = clean.substring(0, colon);
        }
        String suffix = "." + baseDomain;
        if (clean.endsWith(suffix) && clean.length() > suffix.length()) {
            String first = clean.substring(0, clean.length() - suffix.length());
            int dot = first.indexOf('.');
            return dot >= 0 ? first.substring(0, dot) : first;
        }
        return defaultSlug;
    }

    @Override
    public void enter(Long agencyId) {
        Agency agency = agencyRepository.findById(agencyId).orElseThrow(() -> new NotFoundException("Agency not found"));
        TenantContext.set(agency.getId(), zoneOf(agency));
    }

    @Override
    public <T> T callAs(Long agencyId, Supplier<T> work) {
        Agency agency = agencyRepository.findById(agencyId).orElseThrow(() -> new NotFoundException("Agency not found"));
        return TenantContext.callAs(agency.getId(), zoneOf(agency), work);
    }

    @Override
    public void runAs(Long agencyId, Runnable work) {
        callAs(agencyId, () -> {
            work.run();
            return null;
        });
    }

    @Override
    public List<Agency> activeAgencies() {
        return agencyRepository.findByPlatformOwnerFalseAndStatusInOrderByIdAsc(
                List.of(AgencyStatus.TRIAL, AgencyStatus.ACTIVE));
    }

    /** A wrong time zone text in the database must not stop a request or a job: fall back to UTC. */
    public static ZoneId zoneOf(Agency agency) {
        try {
            return ZoneId.of(agency.getTimezone());
        } catch (DateTimeException | NullPointerException ex) {
            return ZoneOffset.UTC;
        }
    }
}
