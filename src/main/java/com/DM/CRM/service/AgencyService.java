package com.DM.CRM.service;

import com.DM.CRM.dto.responseDto.AgencyResponse;
import com.DM.CRM.dto.responseDto.PublicAgencyResponse;
import com.DM.CRM.entity.Agency;

import java.util.List;
import java.util.function.Supplier;

public interface AgencyService {

    /** The signed-in user's agency (GET /api/agency/me). */
    AgencyResponse me();

    /** Login page branding from the host name (pixel.yourapp.com -> slug pixel). Throws 404 when unknown. */
    PublicAgencyResponse byHost(String host);

    /** Id of the agency behind a host name (for the public logo). Throws 404 when unknown. Same rules as byHost. */
    Long publicAgencyIdByHost(String host);

    /** Sets the current thread's agency (id and time zone) from the agencies row. Throws 404 for an unknown id. */
    void enter(Long agencyId);

    <T> T callAs(Long agencyId, Supplier<T> work);

    void runAs(Long agencyId, Runnable work);

    /** Real agencies (TRIAL or ACTIVE) that scheduler jobs must visit. */
    List<Agency> activeAgencies();
}
