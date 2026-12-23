package com.DM.CRM.repository;

import com.DM.CRM.entity.AgencyLogo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** At most one row per agency (unique agency_id), and the tenant filter already limits it to the current agency. */
public interface AgencyLogoRepository extends JpaRepository<AgencyLogo, Long> {

    Optional<AgencyLogo> findFirstByOrderByIdAsc();
}
