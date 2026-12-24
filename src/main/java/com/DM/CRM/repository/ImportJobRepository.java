package com.DM.CRM.repository;

import com.DM.CRM.entity.ImportJob;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {

    /** Row lock: two clicks on "Import now" cannot create the clients twice. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from ImportJob j where j.id = :id and j.type = :type")
    Optional<ImportJob> lockByIdAndType(@Param("id") Long id, @Param("type") String type);
}