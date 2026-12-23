package com.DM.CRM.entity;
import com.DM.CRM.enums.AuditCategory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * One audit entry. Append-only: @Immutable stops Hibernate from ever updating a row, there are no setters,
 * and the repository exposes no delete. It does not extend BaseEntity on purpose (no updatedAt, createdAt is part of the hash).
 */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** One audit chain per agency: Hibernate fills and filters this column. */
    @org.hibernate.annotations.TenantId
    @Column(name = "agency_id", nullable = false, updatable = false)
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30, updatable = false)
    private AuditCategory category;

    @Column(name = "client_id", updatable = false)
    private Long clientId;

    @Column(name = "target_id", updatable = false)
    private Long targetId;

    @Column(name = "actor_user_id", updatable = false)
    private Long actorUserId;

    @Column(name = "actor_name", nullable = false, length = 120, updatable = false)
    private String actorName;

    @Column(name = "actor_role", length = 30, updatable = false)
    private String actorRole;

    @Column(name = "details", nullable = false, length = 1000, updatable = false)
    private String text;

    @Column(name = "prev_hash", nullable = false, length = 64, updatable = false)
    private String prevHash;

    @Column(name = "hash", nullable = false, length = 64, updatable = false)
    private String hash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLog() {
    }

    public AuditLog(AuditCategory category, Long clientId, Long targetId, Long actorUserId, String actorName,
                    String actorRole, String text, String prevHash, String hash, Instant createdAt) {
        this.category = category;
        this.clientId = clientId;
        this.targetId = targetId;
        this.actorUserId = actorUserId;
        this.actorName = actorName;
        this.actorRole = actorRole;
        this.text = text;
        this.prevHash = prevHash;
        this.hash = hash;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public AuditCategory getCategory() { return category; }
    public Long getClientId() { return clientId; }
    public Long getTargetId() { return targetId; }
    public Long getActorUserId() { return actorUserId; }
    public String getActorName() { return actorName; }
    public String getActorRole() { return actorRole; }
    public String getText() { return text; }
    public String getPrevHash() { return prevHash; }
    public String getHash() { return hash; }
    public Instant getCreatedAt() { return createdAt; }
}
