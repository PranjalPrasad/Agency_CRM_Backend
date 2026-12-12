package com.DM.CRM.entity;

import com.DM.CRM.base.BaseEntity;
import com.DM.CRM.enums.LeadSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A sales lead of one client. Stage, owner, attempts and score change ONLY in LeadService, so the timeline is never skipped.
 */
@Entity
@Table(name = "leads")
public class Lead extends BaseEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "campaign_id")
    private Long campaignId;

    @Column(name = "form_link_id")
    private Long formLinkId;

    @Column(name = "external_lead_id", length = 80)
    private String externalLeadId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "email", length = 150)
    private String email;

    @Column(name = "city", length = 100)
    private String city;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private LeadSource source;

    @Column(name = "stage_id", nullable = false)
    private Long stageId;

    @Column(name = "owner_user_id")
    private Long ownerUserId;

    @Column(name = "score", nullable = false)
    private int score;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "contact_count", nullable = false)
    private int contactCount;

    @Column(name = "interested", nullable = false)
    private boolean interested;

    @Column(name = "next_follow_up_date")
    private LocalDate nextFollowUpDate;

    @Column(name = "last_activity_at")
    private Instant lastActivityAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "is_test", nullable = false)
    private boolean test;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "lost_reason", length = 200)
    private String lostReason;

    /** Set when this lead was converted into a client. */
    @Column(name = "converted_client_id")
    private Long convertedClientId;

    public Lead() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCampaignId() { return campaignId; }
    public void setCampaignId(Long campaignId) { this.campaignId = campaignId; }

    public Long getFormLinkId() { return formLinkId; }
    public void setFormLinkId(Long formLinkId) { this.formLinkId = formLinkId; }

    public String getExternalLeadId() { return externalLeadId; }
    public void setExternalLeadId(String externalLeadId) { this.externalLeadId = externalLeadId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public LeadSource getSource() { return source; }
    public void setSource(LeadSource source) { this.source = source; }

    public Long getStageId() { return stageId; }
    public void setStageId(Long stageId) { this.stageId = stageId; }

    public Long getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(Long ownerUserId) { this.ownerUserId = ownerUserId; }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }

    public int getContactCount() { return contactCount; }
    public void setContactCount(int contactCount) { this.contactCount = contactCount; }

    public boolean isInterested() { return interested; }
    public void setInterested(boolean interested) { this.interested = interested; }

    public LocalDate getNextFollowUpDate() { return nextFollowUpDate; }
    public void setNextFollowUpDate(LocalDate nextFollowUpDate) { this.nextFollowUpDate = nextFollowUpDate; }

    public Instant getLastActivityAt() { return lastActivityAt; }
    public void setLastActivityAt(Instant lastActivityAt) { this.lastActivityAt = lastActivityAt; }

    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }

    public boolean isTest() { return test; }
    public void setTest(boolean test) { this.test = test; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Long getConvertedClientId() { return convertedClientId; }
    public void setConvertedClientId(Long convertedClientId) { this.convertedClientId = convertedClientId; }

    public String getLostReason() { return lostReason; }
    public void setLostReason(String lostReason) { this.lostReason = lostReason; }
}