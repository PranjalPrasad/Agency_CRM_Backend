package com.DM.CRM.service.serviceImpl;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.repository.AgencyRepository;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Host name to agency slug, and the time zone fallback. Same package because slugFromHost is package-private. */
class AgencyServiceImplTest {

    private AgencyServiceImpl service() {
        return new AgencyServiceImpl(mock(AgencyRepository.class), mock(com.DM.CRM.repository.AgencyLogoRepository.class), "yourapp.com", "kunash-media");
    }

    @Test
    void subDomainIsTheSlug() {
        assertThat(service().slugFromHost("pixel.yourapp.com")).isEqualTo("pixel");
        assertThat(service().slugFromHost("PIXEL.YourApp.com:8443")).isEqualTo("pixel");
    }

    @Test
    void deeperHostsUseTheFirstLabel() {
        assertThat(service().slugFromHost("pixel.crm.yourapp.com")).isEqualTo("pixel");
    }

    @Test
    void bareDomainLocalhostIpAndEmptyUseTheDefaultAgency() {
        assertThat(service().slugFromHost("yourapp.com")).isEqualTo("kunash-media");
        assertThat(service().slugFromHost("localhost:5510")).isEqualTo("kunash-media");
        assertThat(service().slugFromHost("127.0.0.1")).isEqualTo("kunash-media");
        assertThat(service().slugFromHost(null)).isEqualTo("kunash-media");
        assertThat(service().slugFromHost("  ")).isEqualTo("kunash-media");
    }

    @Test
    void anotherDomainThatOnlyEndsLikeOursIsNotASubDomain() {
        assertThat(service().slugFromHost("evilyourapp.com")).isEqualTo("kunash-media");
    }

    @Test
    void badTimeZoneTextFallsBackToUtc() {
        Agency agency = new Agency();
        agency.setTimezone("Mars/Olympus");
        assertThat(AgencyServiceImpl.zoneOf(agency)).isEqualTo(ZoneOffset.UTC);
        agency.setTimezone(null);
        assertThat(AgencyServiceImpl.zoneOf(agency)).isEqualTo(ZoneOffset.UTC);
    }
}
