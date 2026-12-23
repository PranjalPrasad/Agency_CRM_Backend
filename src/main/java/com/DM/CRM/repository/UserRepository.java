package com.DM.CRM.repository;

import com.DM.CRM.entity.User;
import com.DM.CRM.enums.EntityStatus;
import com.DM.CRM.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByRoleAndStatus(Role role, EntityStatus status);

    /** Forgot-password link: the token is stored as SHA-256 hash only. */
    Optional<User> findByResetTokenHash(String resetTokenHash);

    /** Invite link: the token is stored as SHA-256 hash only. */
    Optional<User> findByInviteTokenHash(String inviteTokenHash);

    @Query("select u from User u where "
            + "(:q is null or lower(u.fullName) like lower(concat('%', :q, '%')) or lower(u.email) like lower(concat('%', :q, '%'))) "
            + "and (:role is null or u.role = :role) "
            + "and (:status is null or u.status = :status)")
    Page<User> search(@Param("q") String q,
                      @Param("role") Role role,
                      @Param("status") EntityStatus status,
                      Pageable pageable);

    // ---- Step 7: who receives a notification (ids only, no full rows)

    @Query("select u.id from User u where u.clientId = :clientId and u.role in :roles and u.status = :status")
    List<Long> findIdsByClientIdAndRoleInAndStatus(@Param("clientId") Long clientId,
                                                   @Param("roles") Collection<Role> roles,
                                                   @Param("status") EntityStatus status);

    @Query("select u.id from User u where u.role = :role and u.status = :status")
    List<Long> findIdsByRoleAndStatus(@Param("role") Role role, @Param("status") EntityStatus status);

    @Query("select u.id from User u where u.id in :ids and u.status = :status")
    List<Long> findIdsByIdInAndStatus(@Param("ids") Collection<Long> ids, @Param("status") EntityStatus status);

    @org.springframework.data.jpa.repository.Query("select new com.DM.CRM.dto.responseDto.OptionResponse(e.id, e.fullName) "
            + "from User e where e.status = com.DM.CRM.enums.EntityStatus.ACTIVE and e.role not in (com.DM.CRM.enums.Role.CLIENT_ADMIN, com.DM.CRM.enums.Role.CLIENT_VIEWER) "
            + "and lower(e.fullName) like lower(concat('%', :q, '%')) order by e.fullName")
    java.util.List<com.DM.CRM.dto.responseDto.OptionResponse> findOptions(@org.springframework.data.repository.query.Param("q") String q,
                                                                          org.springframework.data.domain.Pageable limit);
}