package com.DM.CRM.repository;

import com.DM.CRM.dto.responseDto.ClientLogoVersion;
import com.DM.CRM.entity.ClientLogo;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ClientLogoRepository extends JpaRepository<ClientLogo, Long> {

    Optional<ClientLogo> findByClientId(Long clientId);

    @Query("select new com.DM.CRM.dto.responseDto.ClientLogoVersion(l.clientId, l.sha256) from ClientLogo l "
            + "where l.clientId in :ids")
    List<ClientLogoVersion> findVersions(@Param("ids") Collection<Long> ids);
}