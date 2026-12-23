package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.StageKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * One column of the lead pipeline. Agency wide. kind says if the stage is open, won or lost.
 */
@Entity
@Table(name = "pipeline_stages")
public class PipelineStage extends TenantEntity {

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private StageKind kind;

    @Column(name = "active", nullable = false)
    private boolean active;

    public PipelineStage() {
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }

    public StageKind getKind() { return kind; }
    public void setKind(StageKind kind) { this.kind = kind; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
