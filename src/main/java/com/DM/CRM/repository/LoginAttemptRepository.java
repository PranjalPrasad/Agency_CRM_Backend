package com.DM.CRM.repository;

import com.DM.CRM.entity.LoginAttempt;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {

    Page<LoginAttempt> findByEmailIgnoreCase(String email, Pageable pageable);

    /** The Owner of an agency sees only the attempts of that agency. */
    Page<LoginAttempt> findByAgencyId(Long agencyId, Pageable pageable);

    Page<LoginAttempt> findByAgencyIdAndEmailIgnoreCase(Long agencyId, String email, Pageable pageable);
}
