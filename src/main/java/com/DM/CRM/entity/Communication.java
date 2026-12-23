package com.DM.CRM.entity;
import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.CommunicationDirection;
import com.DM.CRM.enums.CommunicationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of the client communication timeline: meeting, message, decision, change or promise.
 */
@Entity
@Table(name = "communications")
public class Communication extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private CommunicationType type;

    @Column(name = "via", length = 30)
    private String via;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", length = 10)
    private CommunicationDirection direction;

    @Column(name = "comm_date", nullable = false)
    private LocalDate commDate;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "detail", columnDefinition = "TEXT")
    private String detail;

    @Column(name = "change_text", columnDefinition = "TEXT")
    private String changeText;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "done", nullable = false)
    private boolean done;

    @Column(name = "done_at")
    private Instant doneAt;

    @Column(name = "logged_by_user_id")
    private Long loggedByUserId;

    @Column(name = "logged_by_name", nullable = false, length = 120)
    private String loggedByName;

    public Communication() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public CommunicationType getType() { return type; }
    public void setType(CommunicationType type) { this.type = type; }

    public String getVia() { return via; }
    public void setVia(String via) { this.via = via; }

    public CommunicationDirection getDirection() { return direction; }
    public void setDirection(CommunicationDirection direction) { this.direction = direction; }

    public LocalDate getCommDate() { return commDate; }
    public void setCommDate(LocalDate commDate) { this.commDate = commDate; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }

    public String getChangeText() { return changeText; }
    public void setChangeText(String changeText) { this.changeText = changeText; }

    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }

    public boolean isDone() { return done; }
    public void setDone(boolean done) { this.done = done; }

    public Instant getDoneAt() { return doneAt; }
    public void setDoneAt(Instant doneAt) { this.doneAt = doneAt; }

    public Long getLoggedByUserId() { return loggedByUserId; }
    public void setLoggedByUserId(Long loggedByUserId) { this.loggedByUserId = loggedByUserId; }

    public String getLoggedByName() { return loggedByName; }
    public void setLoggedByName(String loggedByName) { this.loggedByName = loggedByName; }
}
