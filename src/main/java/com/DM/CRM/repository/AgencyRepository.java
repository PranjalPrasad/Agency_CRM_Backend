package com.DM.CRM.repository;

import com.DM.CRM.entity.Agency;
import com.DM.CRM.enums.AgencyStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AgencyRepository extends JpaRepository<Agency, Long> {

    Optional<Agency> findBySlug(String slug);

    /** The agencies the scheduler visits: real customers only (the platform workspace is skipped). */
    List<Agency> findByPlatformOwnerFalseAndStatusInOrderByIdAsc(Collection<AgencyStatus> statuses);
}
