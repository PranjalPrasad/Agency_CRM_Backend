package com.DM.CRM.repository;

import com.DM.CRM.entity.ClientHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface ClientHistoryRepository extends JpaRepository<ClientHistory, Long> {

    @Query("select h from ClientHistory h where (:all = true or h.clientId in :ids) "
            + "and (:clientId is null or h.clientId = :clientId) order by h.id desc")
    Page<ClientHistory> search(@Param("all") boolean all,
                               @Param("ids") Collection<Long> ids,
                               @Param("clientId") Long clientId,
                               Pageable pageable);
}