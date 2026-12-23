package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.TaskLogKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * One comment or activity line of a task. createdBy (from BaseEntity) is who wrote or did it.
 * kind SYSTEM lines are shown as "System".
 */
@Entity
@Table(name = "task_logs")
public class TaskLog extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private TaskLogKind kind;

    @Column(name = "text", nullable = false, length = 1000)
    private String text;

    public TaskLog() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }

    public TaskLogKind getKind() { return kind; }
    public void setKind(TaskLogKind kind) { this.kind = kind; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}