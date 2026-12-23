package com.DM.CRM.repository;

import com.DM.CRM.entity.ClientLogo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClientLogoRepository extends JpaRepository<ClientLogo, Long> {

    Optional<ClientLogo> findByClientId(Long clientId);
}
