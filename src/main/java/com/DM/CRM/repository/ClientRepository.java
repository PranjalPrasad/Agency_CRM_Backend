package com.DM.CRM.repository;


import com.DM.CRM.entity.Client;
import com.DM.CRM.enums.EntityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;

public interface ClientRepository extends JpaRepository<Client, Long>, ClientSearchRepository {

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

    /** For the summary cards: everything the user may see, except archived clients. */
    @Query("select c from Client c where (:all = true or c.id in :ids) "
            + "and c.status <> com.DM.CRM.enums.EntityStatus.ARCHIVED")
    java.util.List<Client> findVisible(@Param("all") boolean all, @Param("ids") Collection<Long> ids);

    @Query("select new com.DM.CRM.dto.responseDto.ClientCountRow(x.clientId, count(x)) from Campaign x "
            + "where x.clientId in :ids group by x.clientId")
    java.util.List<com.DM.CRM.dto.responseDto.ClientCountRow> countCampaigns(@Param("ids") Collection<Long> ids);

    @Query("select new com.DM.CRM.dto.responseDto.ClientCountRow(x.clientId, count(x)) from Lead x "
            + "where x.clientId in :ids group by x.clientId")
    java.util.List<com.DM.CRM.dto.responseDto.ClientCountRow> countLeads(@Param("ids") Collection<Long> ids);

    @Query("select new com.DM.CRM.dto.responseDto.ClientSpendRow(x.clientId, sum(x.spend)) from CampaignMetric x "
            + "where x.clientId in :ids group by x.clientId")
    java.util.List<com.DM.CRM.dto.responseDto.ClientSpendRow> sumSpend(@Param("ids") Collection<Long> ids);

    @Query("select new com.DM.CRM.dto.responseDto.PendingApprovalResponse(x.id, x.title, x.submittedAt) "
            + "from Creative x where x.clientId = :clientId "
            + "and x.status = com.DM.CRM.enums.CreativeStatus.WAITING_FOR_APPROVAL order by x.submittedAt desc")
    java.util.List<com.DM.CRM.dto.responseDto.PendingApprovalResponse> findPendingApprovals(
            @Param("clientId") Long clientId, Pageable limit);
}