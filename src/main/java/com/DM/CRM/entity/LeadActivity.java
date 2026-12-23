package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.ActivityOutcome;
import com.DM.CRM.enums.ActivityType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * One line of a lead's timeline: a call, message, meeting, note or a system line.
 */
@Entity
@Table(name = "lead_activities")
public class LeadActivity extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "lead_id", nullable = false)
    private Long leadId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ActivityType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", length = 20)
    private ActivityOutcome outcome;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "next_follow_up_date")
    private LocalDate nextFollowUpDate;

    public LeadActivity() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getLeadId() { return leadId; }
    public void setLeadId(Long leadId) { this.leadId = leadId; }

    public ActivityType getType() { return type; }
    public void setType(ActivityType type) { this.type = type; }

    public ActivityOutcome getOutcome() { return outcome; }
    public void setOutcome(ActivityOutcome outcome) { this.outcome = outcome; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public LocalDate getNextFollowUpDate() { return nextFollowUpDate; }
    public void setNextFollowUpDate(LocalDate nextFollowUpDate) { this.nextFollowUpDate = nextFollowUpDate; }
}
