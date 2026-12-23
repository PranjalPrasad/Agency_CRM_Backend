package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.ApprovalAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Append-only history of a creative: submitted, approved, changes requested, marked outdated.
 * createdBy (from BaseEntity) is the CRM user who did it. decidedByName is the client person who decided.
 */
@Entity
@Table(name = "approvals")
public class ApprovalRecord extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "creative_id", nullable = false)
    private Long creativeId;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    private ApprovalAction action;

    @Column(name = "comment", length = 500)
    private String comment;

    @Column(name = "decided_by_name", length = 150)
    private String decidedByName;

    @Column(name = "recorded_by_agency", nullable = false)
    private boolean recordedByAgency;

    public ApprovalRecord() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCreativeId() { return creativeId; }
    public void setCreativeId(Long creativeId) { this.creativeId = creativeId; }

    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }

    public ApprovalAction getAction() { return action; }
    public void setAction(ApprovalAction action) { this.action = action; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public String getDecidedByName() { return decidedByName; }
    public void setDecidedByName(String decidedByName) { this.decidedByName = decidedByName; }

    public boolean isRecordedByAgency() { return recordedByAgency; }
    public void setRecordedByAgency(boolean recordedByAgency) { this.recordedByAgency = recordedByAgency; }
}