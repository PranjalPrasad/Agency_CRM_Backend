package com.DM.CRM.repository;

import com.DM.CRM.entity.Lead;
import com.DM.CRM.enums.LeadSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LeadRepository extends JpaRepository<Lead, Long> {

    boolean existsByClientIdAndExternalLeadId(Long clientId, String externalLeadId);

    boolean existsByClientIdAndPhone(Long clientId, String phone);

    boolean existsByClientIdAndPhoneAndIdNot(Long clientId, String phone, Long id);

    long countByStageId(Long stageId);

    /**
     * allClients = true for the Owner (ids is ignored). Everybody else passes the client ids they may open
     * (never an empty list: pass List.of(-1L)). today is only used when dueOnly = true (follow-up date reached).
     * includeTests = false hides test leads.
     */
    @Query("select l from Lead l where (:allClients = true or l.clientId in :ids) "
            + "and l.convertedClientId is null "
            + "and (:includeTests = true or l.test = false) "
            + "and (:campaignId is null or l.campaignId = :campaignId) "
            + "and (:stageId is null or l.stageId = :stageId) "
            + "and (:ownerUserId is null or l.ownerUserId = :ownerUserId) "
            + "and (:source is null or l.source = :source) "
            + "and (:dueOnly = false or (l.nextFollowUpDate is not null and l.nextFollowUpDate <= :today)) "
            + "and (:q is null or (lower(l.name) like lower(concat('%', :q, '%')) "
            + "     or l.phone like concat('%', :q, '%') "
            + "     or lower(l.email) like lower(concat('%', :q, '%'))))")
    Page<Lead> search(@Param("allClients") boolean allClients,
                      @Param("ids") Collection<Long> ids,
                      @Param("includeTests") boolean includeTests,
                      @Param("campaignId") Long campaignId,
                      @Param("stageId") Long stageId,
                      @Param("ownerUserId") Long ownerUserId,
                      @Param("source") LeadSource source,
                      @Param("dueOnly") boolean dueOnly,
                      @Param("today") LocalDate today,
                      @Param("q") String q,
                      Pageable pageable);

    /** Rows of [stageId, count] (test leads left out) for the cards on top of the Leads screen. */
    @Query("select l.stageId, count(l) from Lead l where (:allClients = true or l.clientId in :ids) "
            + "and l.test = false and l.convertedClientId is null group by l.stageId")
    List<Object[]> countPerStage(@Param("allClients") boolean allClients, @Param("ids") Collection<Long> ids);

    /** Open leads whose follow-up date is between from and to (both included). Test leads left out. */
    @Query("select count(l) from Lead l, PipelineStage s where l.stageId = s.id "
            + "and s.kind = com.DM.CRM.enums.StageKind.OPEN and l.test = false "
            + "and (:allClients = true or l.clientId in :ids) "
            + "and l.nextFollowUpDate is not null and l.nextFollowUpDate between :from and :to")
    long countFollowUps(@Param("allClients") boolean allClients,
                        @Param("ids") Collection<Long> ids,
                        @Param("from") LocalDate from,
                        @Param("to") LocalDate to);

    /** For LeadFollowUpJob (Step 18): open leads whose follow-up date has come. */
    @Query("select l from Lead l, PipelineStage s where l.stageId = s.id "
            + "and s.kind = com.DM.CRM.enums.StageKind.OPEN and l.test = false "
            + "and l.nextFollowUpDate is not null and l.nextFollowUpDate <= :date")
    List<Lead> findDueFollowUps(@Param("date") LocalDate date);
}