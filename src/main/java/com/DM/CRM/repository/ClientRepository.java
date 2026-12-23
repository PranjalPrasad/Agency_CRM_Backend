package com.DM.CRM.repository;


import com.DM.CRM.entity.Client;
import com.DM.CRM.enums.EntityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface ClientRepository extends JpaRepository<Client, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /**
     * Client list. allClients = true for the Owner (ids is ignored).
     * For everybody else pass the ids they may open (never an empty list: pass List.of(-1L) instead).
     */
    @Query("select c from Client c where "
            + "(:allClients = true or c.id in :ids) "
            + "and (:q is null or lower(c.name) like lower(concat('%', :q, '%')) "
            + "     or lower(c.contactName) like lower(concat('%', :q, '%')) "
            + "     or lower(c.email) like lower(concat('%', :q, '%'))) "
            + "and (:status is null or c.status = :status) "
            + "and (:managerUserId is null or c.managerUserId = :managerUserId)")
    Page<Client> search(@Param("allClients") boolean allClients,
                        @Param("ids") Collection<Long> ids,
                        @Param("q") String q,
                        @Param("status") EntityStatus status,
                        @Param("managerUserId") Long managerUserId,
                        Pageable pageable);

    @org.springframework.data.jpa.repository.Query("select new com.DM.CRM.dto.responseDto.OptionResponse(e.id, e.name) "
            + "from Client e where e.status = com.DM.CRM.enums.EntityStatus.ACTIVE and (:all = true or e.id in :ids) "
            + "and lower(e.name) like lower(concat('%', :q, '%')) order by e.name")
    java.util.List<com.DM.CRM.dto.responseDto.OptionResponse> findOptions(@org.springframework.data.repository.query.Param("q") String q, @org.springframework.data.repository.query.Param("all") boolean all, @org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids,
                                                                          org.springframework.data.domain.Pageable limit);
}